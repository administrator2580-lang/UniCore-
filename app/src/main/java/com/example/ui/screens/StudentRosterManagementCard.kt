package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.StudentRosterEntry
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.UiState
import com.unicore.core.directory.DirectoryGrouping
import com.unicore.core.directory.RosterClaimFilter
import com.unicore.core.directory.RosterFolderGroup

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
    var expandedFolderKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportRosterUri(uri)
    }

    val entries = (rosterState as? UiState.Success)?.data.orEmpty()
    val hasSearchQuery = searchQuery.isNotBlank()
    val filtered = remember(entries, searchQuery) {
        DirectoryGrouping.filterRosterEntries(entries, searchQuery)
    }
    val folders = remember(filtered) {
        DirectoryGrouping.groupRosterByDeptAndYear(filtered)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_roster_management_card"),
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
                        text = strings.rosterManagementTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text(
                        text = "${entries.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
                trailingIcon = {
                    if (hasSearchQuery) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = if (isAr) "مسح البحث" else "Clear search"
                            )
                        }
                    }
                },
                placeholder = { Text(if (isAr) "ابحث بالكود أو الاسم أو السكشن..." else "Search by code, name, or section...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("roster_search_input")
            )

            if (entries.isEmpty()) {
                Text(
                    text = if (isAr) "لا توجد سجلات في كشف الطلاب بعد." else "No student roster entries yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (folders.isEmpty()) {
                Text(
                    text = if (isAr) "لا توجد نتائج مطابقة للبحث في كشف الطلاب." else "No matching student roster records.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                folders.forEach { folder ->
                    val isExpanded = hasSearchQuery || folder.folderKey in expandedFolderKeys
                    RosterFolderAccordionCard(
                        folder = folder,
                        isExpanded = isExpanded,
                        hasSearchQuery = hasSearchQuery,
                        isAr = isAr,
                        canDeleteRoster = canDeleteRoster,
                        onToggleExpand = {
                            expandedFolderKeys = if (folder.folderKey in expandedFolderKeys) {
                                expandedFolderKeys - folder.folderKey
                            } else {
                                expandedFolderKeys + folder.folderKey
                            }
                        },
                        onEditEntry = { editingEntry = it },
                        onUnlinkRosterClaim = onUnlinkRosterClaim,
                        onDeleteRosterEntry = onDeleteRosterEntry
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
private fun RosterFolderAccordionCard(
    folder: RosterFolderGroup,
    isExpanded: Boolean,
    hasSearchQuery: Boolean,
    isAr: Boolean,
    canDeleteRoster: Boolean,
    onToggleExpand: () -> Unit,
    onEditEntry: (StudentRosterEntry) -> Unit,
    onUnlinkRosterClaim: (String) -> Unit,
    onDeleteRosterEntry: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedSectionKey by remember(folder.folderKey) { mutableStateOf(DirectoryGrouping.SECTION_ALL) }
    var selectedClaimFilter by remember(folder.folderKey) { mutableStateOf(RosterClaimFilter.ALL) }
    var visibleLimit by remember(folder.folderKey) { mutableIntStateOf(40) }

    // Keep section keys aligned when search narrows down results or sections change
    val availableSectionKeys = remember(folder.sectionOptions) {
        folder.sectionOptions.map { it.key }.toSet()
    }
    val effectiveSectionKey = when {
        selectedSectionKey == DirectoryGrouping.SECTION_ALL -> DirectoryGrouping.SECTION_ALL
        selectedSectionKey in availableSectionKeys -> selectedSectionKey
        hasSearchQuery -> DirectoryGrouping.SECTION_ALL
        else -> DirectoryGrouping.SECTION_ALL
    }

    val (secTotal, secClaimed, secUnclaimed) = remember(folder.entries, effectiveSectionKey) {
        DirectoryGrouping.computeClaimCountsForSection(folder.entries, effectiveSectionKey)
    }
    val displayedEntries = remember(folder.entries, effectiveSectionKey, selectedClaimFilter) {
        DirectoryGrouping.filterRosterFolderEntries(
            entries = folder.entries,
            sectionKey = effectiveSectionKey,
            claimFilter = selectedClaimFilter
        )
    }

    val folderTitle = remember(folder, isAr) {
        when {
            folder.isUnspecified -> if (isAr) "غير محدد القسم / الفرقة" else "Unspecified Dept / Year"
            folder.departmentName != null && folder.academicYear != null ->
                if (isAr) "كشف طلاب ${folder.departmentName} — ${folder.academicYear}"
                else "${folder.departmentName} — ${folder.academicYear}"
            folder.departmentName != null ->
                if (isAr) "كشف طلاب ${folder.departmentName} — غير محدد الفرقة"
                else "${folder.departmentName} — Unspecified Year"
            else ->
                if (isAr) "غير محدد القسم — ${folder.academicYear}"
                else "Unspecified Dept — ${folder.academicYear}"
        }
    }

    Surface(
        color = if (isExpanded) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                folder.isUnspecified -> MaterialTheme.colorScheme.outlineVariant
                isExpanded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("roster_folder_${folder.folderKey}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                        contentDescription = null,
                        tint = if (folder.isUnspecified) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = folderTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.extraSmall
                            ) {
                                Text(
                                    text = if (isAr) "${folder.totalCount} طالب" else "${folder.totalCount} students",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.extraSmall
                            ) {
                                Text(
                                    text = if (isAr) "مربوط: ${folder.claimedCount}" else "Linked: ${folder.claimedCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (folder.unclaimedCount > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = if (isAr) "غير مربوط: ${folder.unclaimedCount}" else "Unlinked: ${folder.unclaimedCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = folderTitle,
                    tint = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Section quick filters
                    if (folder.sectionOptions.isNotEmpty()) {
                        Text(
                            text = if (isAr) "تصفية حسب السكشن:" else "Filter by section:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = effectiveSectionKey == DirectoryGrouping.SECTION_ALL,
                                onClick = {
                                    selectedSectionKey = DirectoryGrouping.SECTION_ALL
                                    visibleLimit = 40
                                },
                                label = {
                                    Text(if (isAr) "الكل (${folder.totalCount})" else "All (${folder.totalCount})")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                            folder.sectionOptions.forEach { secOpt ->
                                val secLabel = when {
                                    secOpt.key == DirectoryGrouping.SECTION_UNSPECIFIED ->
                                        if (isAr) "بدون سكشن" else "No Section"
                                    secOpt.key == "ALL" ->
                                        if (isAr) "عام" else "General"
                                    secOpt.sampleLabel.isNotBlank() -> secOpt.sampleLabel
                                    secOpt.sectionNumber != null ->
                                        if (isAr) "سكشن ${secOpt.sectionNumber}" else "Sec ${secOpt.sectionNumber}"
                                    else -> secOpt.key
                                }
                                val isSecSelected = effectiveSectionKey == secOpt.key ||
                                    (hasSearchQuery && folder.sectionOptions.size == 1)
                                FilterChip(
                                    selected = isSecSelected && effectiveSectionKey != DirectoryGrouping.SECTION_ALL,
                                    onClick = {
                                        selectedSectionKey = if (effectiveSectionKey == secOpt.key) {
                                            DirectoryGrouping.SECTION_ALL
                                        } else {
                                            secOpt.key
                                        }
                                        visibleLimit = 40
                                    },
                                    label = { Text("$secLabel (${secOpt.count})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                        }
                    }

                    // Claim status filters (combinable with section filter & search)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedClaimFilter == RosterClaimFilter.ALL,
                            onClick = {
                                selectedClaimFilter = RosterClaimFilter.ALL
                                visibleLimit = 40
                            },
                            label = {
                                Text(if (isAr) "الكل ($secTotal)" else "All ($secTotal)")
                            }
                        )
                        FilterChip(
                            selected = selectedClaimFilter == RosterClaimFilter.CLAIMED,
                            onClick = {
                                selectedClaimFilter = RosterClaimFilter.CLAIMED
                                visibleLimit = 40
                            },
                            label = {
                                Text(if (isAr) "مربوط ($secClaimed)" else "Linked ($secClaimed)")
                            }
                        )
                        FilterChip(
                            selected = selectedClaimFilter == RosterClaimFilter.UNCLAIMED,
                            onClick = {
                                selectedClaimFilter = RosterClaimFilter.UNCLAIMED
                                visibleLimit = 40
                            },
                            label = {
                                Text(if (isAr) "غير مربوط ($secUnclaimed)" else "Unlinked ($secUnclaimed)")
                            }
                        )
                    }

                    if (displayedEntries.isEmpty()) {
                        Text(
                            text = if (isAr) "لا يوجد طلاب مطابقون للفلتر المحدد." else "No students match the selected filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        displayedEntries.take(visibleLimit).forEach { entry ->
                            RosterStudentItemCard(
                                entry = entry,
                                canDeleteRoster = canDeleteRoster,
                                onEdit = { onEditEntry(entry) },
                                onUnlink = { onUnlinkRosterClaim(entry.studentCode) },
                                onDelete = { onDeleteRosterEntry(entry.studentCode) }
                            )
                        }
                        if (displayedEntries.size > visibleLimit) {
                            OutlinedButton(
                                onClick = { visibleLimit += 40 },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val remaining = displayedEntries.size - visibleLimit
                                Text(
                                    if (isAr) "عرض المزيد ($remaining متبقي)"
                                    else "Show more ($remaining remaining)"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RosterStudentItemCard(
    entry: StudentRosterEntry,
    canDeleteRoster: Boolean,
    onEdit: () -> Unit,
    onUnlink: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isClaimed = !entry.claimedByUid.isNullOrBlank()

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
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
                            color = MaterialTheme.colorScheme.primary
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
                OutlinedButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(strings.editCourseAction)
                }
                if (isClaimed) {
                    OutlinedButton(onClick = onUnlink) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.unlinkRosterClaimAction)
                    }
                }
                if (canDeleteRoster) {
                    OutlinedButton(
                        onClick = onDelete,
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
