package com.unicore.core.directory

import com.example.data.model.RoleInvite
import com.example.data.model.StudentRosterEntry
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.util.ArabicNormalizer
import java.util.Locale

enum class RosterClaimFilter {
    ALL,
    CLAIMED,
    UNCLAIMED
}

data class RosterSectionOption(
    val key: String,
    val sampleLabel: String,
    val sectionNumber: Int?,
    val count: Int,
    val sortOrder: Int
)

data class RosterFolderGroup(
    val folderKey: String,
    val departmentName: String?,
    val academicYear: String?,
    val isUnspecified: Boolean,
    val entries: List<StudentRosterEntry>,
    val claimedCount: Int,
    val unclaimedCount: Int,
    val sectionOptions: List<RosterSectionOption>
) {
    val totalCount: Int get() = entries.size
}

enum class RoleFolderType {
    SUPER_ADMIN,
    ADMIN,
    DOCTOR_TA,
    STUDENT
}

data class AccountDirectoryItem(
    val user: UserProfile,
    val emailHint: String?
)

data class AccountRoleFolder(
    val roleType: RoleFolderType,
    val items: List<AccountDirectoryItem>,
    val activeCount: Int,
    val restrictedCount: Int
) {
    val totalCount: Int get() = items.size
}

object DirectoryGrouping {
    const val SECTION_ALL = "__ALL__"
    const val SECTION_UNSPECIFIED = "__NONE__"
    const val UNSPECIFIED_FOLDER_KEY = "__UNSPECIFIED__"

    fun normalizedRosterSectionKey(rawSection: String?): String {
        val trimmed = rawSection?.trim().orEmpty()
        if (trimmed.isBlank()) return SECTION_UNSPECIFIED
        return ArabicNormalizer.normalizeSectionKey(trimmed)
    }

    fun matchesRosterQuery(entry: StudentRosterEntry, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        val normQ = ArabicNormalizer.normalizeArabicName(q)
        return entry.studentCode.contains(q, ignoreCase = true) ||
            entry.studentName.contains(q, ignoreCase = true) ||
            (normQ.isNotEmpty() && ArabicNormalizer.normalizeArabicName(entry.studentName).contains(normQ)) ||
            (entry.normalizedName.isNotBlank() && normQ.isNotEmpty() && entry.normalizedName.contains(normQ)) ||
            (entry.sectionName?.contains(q, ignoreCase = true) == true) ||
            (normQ.isNotEmpty() && !entry.sectionName.isNullOrBlank() &&
                ArabicNormalizer.normalizeArabicName(entry.sectionName).contains(normQ)) ||
            (entry.departmentName?.contains(q, ignoreCase = true) == true) ||
            (entry.academicYear?.contains(q, ignoreCase = true) == true)
    }

    fun filterRosterEntries(
        entries: List<StudentRosterEntry>,
        query: String
    ): List<StudentRosterEntry> {
        if (query.isBlank()) return entries
        return entries.filter { matchesRosterQuery(it, query) }
    }

    fun groupRosterByDeptAndYear(entries: List<StudentRosterEntry>): List<RosterFolderGroup> {
        if (entries.isEmpty()) return emptyList()

        data class FolderKeyParts(
            val key: String,
            val deptDisplay: String?,
            val yearDisplay: String?,
            val isUnspecified: Boolean
        )

        fun resolveParts(entry: StudentRosterEntry): FolderKeyParts {
            val rawDept = entry.departmentName?.trim()?.takeIf { it.isNotBlank() }
            val rawYear = entry.academicYear?.trim()?.takeIf { it.isNotBlank() }
            if (rawDept == null && rawYear == null) {
                return FolderKeyParts(
                    key = UNSPECIFIED_FOLDER_KEY,
                    deptDisplay = null,
                    yearDisplay = null,
                    isUnspecified = true
                )
            }
            val normDept = rawDept?.let {
                ArabicNormalizer.normalizeArabicName(it)
                    .removePrefix("قسم ")
                    .trim()
                    .ifBlank { ArabicNormalizer.normalizeArabicName(it) }
            }.orEmpty()
            val normYear = when {
                rawYear == null -> ""
                ArabicNormalizer.isYearOneLabel(rawYear) -> "year_1"
                else -> ArabicNormalizer.normalizeArabicName(rawYear)
            }
            val key = "dept:$normDept|year:$normYear"
            return FolderKeyParts(
                key = key,
                deptDisplay = rawDept,
                yearDisplay = rawYear,
                isUnspecified = false
            )
        }

        val grouped = LinkedHashMap<String, MutableList<StudentRosterEntry>>()
        val keyMeta = HashMap<String, FolderKeyParts>()

        for (entry in entries) {
            val parts = resolveParts(entry)
            grouped.getOrPut(parts.key) { mutableListOf() }.add(entry)
            val existing = keyMeta[parts.key]
            if (existing == null) {
                keyMeta[parts.key] = parts
            } else {
                keyMeta[parts.key] = existing.copy(
                    deptDisplay = existing.deptDisplay ?: parts.deptDisplay,
                    yearDisplay = existing.yearDisplay ?: parts.yearDisplay
                )
            }
        }

        return grouped.entries.map { (key, list) ->
            val meta = keyMeta[key]!!
            val sortedEntries = list.sortedWith(
                compareBy<StudentRosterEntry> { sectionSortOrder(normalizedRosterSectionKey(it.sectionName), it.sectionName) }
                    .thenBy { it.studentCode }
            )
            val claimed = sortedEntries.count { !it.claimedByUid.isNullOrBlank() }
            val sectionOptions = buildSectionOptions(sortedEntries)
            RosterFolderGroup(
                folderKey = key,
                departmentName = meta.deptDisplay,
                academicYear = meta.yearDisplay,
                isUnspecified = meta.isUnspecified,
                entries = sortedEntries,
                claimedCount = claimed,
                unclaimedCount = sortedEntries.size - claimed,
                sectionOptions = sectionOptions
            )
        }.sortedWith(
            compareBy<RosterFolderGroup> { it.isUnspecified }
                .thenBy { it.departmentName == null || it.academicYear == null }
                .thenBy { (it.departmentName ?: "\uFFFF").lowercase(Locale.ROOT) }
                .thenBy { yearSortOrder(it.academicYear) }
                .thenBy { (it.academicYear ?: "\uFFFF").lowercase(Locale.ROOT) }
        )
    }

    fun filterRosterFolderEntries(
        entries: List<StudentRosterEntry>,
        sectionKey: String = SECTION_ALL,
        claimFilter: RosterClaimFilter = RosterClaimFilter.ALL
    ): List<StudentRosterEntry> {
        return entries.filter { entry ->
            val secOk = sectionKey == SECTION_ALL || normalizedRosterSectionKey(entry.sectionName) == sectionKey
            val isClaimed = !entry.claimedByUid.isNullOrBlank()
            val claimOk = when (claimFilter) {
                RosterClaimFilter.ALL -> true
                RosterClaimFilter.CLAIMED -> isClaimed
                RosterClaimFilter.UNCLAIMED -> !isClaimed
            }
            secOk && claimOk
        }
    }

    fun computeClaimCountsForSection(
        entries: List<StudentRosterEntry>,
        sectionKey: String
    ): Triple<Int, Int, Int> {
        val slice = if (sectionKey == SECTION_ALL) entries
        else entries.filter { normalizedRosterSectionKey(it.sectionName) == sectionKey }
        val claimed = slice.count { !it.claimedByUid.isNullOrBlank() }
        val unclaimed = slice.size - claimed
        return Triple(slice.size, claimed, unclaimed)
    }

    fun buildSectionOptions(entries: List<StudentRosterEntry>): List<RosterSectionOption> {
        if (entries.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<String, MutableList<StudentRosterEntry>>()
        for (entry in entries) {
            val secKey = normalizedRosterSectionKey(entry.sectionName)
            buckets.getOrPut(secKey) { mutableListOf() }.add(entry)
        }
        return buckets.entries.map { (secKey, list) ->
            val sample = list.firstNotNullOfOrNull { it.sectionName?.trim()?.takeIf { s -> s.isNotBlank() } }
                ?: ""
            val num = if (secKey == SECTION_UNSPECIFIED || secKey == "ALL") null
            else ArabicNormalizer.extractSectionNumber(sample.ifBlank { secKey })
            RosterSectionOption(
                key = secKey,
                sampleLabel = sample,
                sectionNumber = num,
                count = list.size,
                sortOrder = sectionSortOrder(secKey, sample)
            )
        }.sortedWith(
            compareBy<RosterSectionOption> { it.sortOrder }
                .thenBy { it.sampleLabel.lowercase(Locale.ROOT) }
        )
    }

    fun filterInvites(
        invites: List<RoleInvite>,
        rawQuery: String
    ): List<RoleInvite> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return invites
        val normQ = ArabicNormalizer.normalizeArabicName(q)
        return invites.filter { invite ->
            invite.email.contains(q, ignoreCase = true) ||
                invite.displayNameHint.contains(q, ignoreCase = true) ||
                (normQ.isNotEmpty() && ArabicNormalizer.normalizeArabicName(invite.displayNameHint).contains(normQ)) ||
                invite.assignedRole.contains(q, ignoreCase = true)
        }
    }

    fun groupUsersByRoleFolder(
        users: List<UserProfile>,
        invites: List<RoleInvite>,
        rawQuery: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AccountRoleFolder> {
        val emailByUid = HashMap<String, String>()
        for (invite in invites) {
            val uid = invite.claimedByUid?.trim()?.takeIf { it.isNotBlank() } ?: continue
            if (invite.email.isNotBlank()) {
                emailByUid[uid] = invite.email
            }
        }

        val q = rawQuery.trim()
        val normQ = if (q.isNotEmpty()) ArabicNormalizer.normalizeArabicName(q) else ""

        val byRole = mapOf(
            RoleFolderType.SUPER_ADMIN to mutableListOf<AccountDirectoryItem>(),
            RoleFolderType.ADMIN to mutableListOf<AccountDirectoryItem>(),
            RoleFolderType.DOCTOR_TA to mutableListOf<AccountDirectoryItem>(),
            RoleFolderType.STUDENT to mutableListOf<AccountDirectoryItem>()
        )

        for (user in users) {
            val emailHint = emailByUid[user.userId]
            if (q.isNotEmpty()) {
                val matches = user.displayName.contains(q, ignoreCase = true) ||
                    (normQ.isNotEmpty() && ArabicNormalizer.normalizeArabicName(user.displayName).contains(normQ)) ||
                    (user.studentCode?.contains(q, ignoreCase = true) == true) ||
                    (emailHint?.contains(q, ignoreCase = true) == true) ||
                    (user.departmentName?.contains(q, ignoreCase = true) == true) ||
                    (user.academicYear?.contains(q, ignoreCase = true) == true) ||
                    (user.sectionName?.contains(q, ignoreCase = true) == true) ||
                    user.role.contains(q, ignoreCase = true)
                if (!matches) continue
            }

            val folderType = when (UserRole.fromRaw(user.role)) {
                UserRole.SUPER_ADMIN -> RoleFolderType.SUPER_ADMIN
                UserRole.ADMIN -> RoleFolderType.ADMIN
                UserRole.DOCTOR -> RoleFolderType.DOCTOR_TA
                UserRole.STUDENT -> RoleFolderType.STUDENT
            }
            byRole.getValue(folderType).add(AccountDirectoryItem(user = user, emailHint = emailHint))
        }

        return listOf(
            RoleFolderType.SUPER_ADMIN,
            RoleFolderType.ADMIN,
            RoleFolderType.DOCTOR_TA,
            RoleFolderType.STUDENT
        ).map { type ->
            val items = byRole.getValue(type)
                .sortedBy { it.user.displayName.lowercase(Locale.ROOT) }
            val restricted = items.count { it.user.accountDisabled || it.user.banUntilMillis > nowMillis }
            AccountRoleFolder(
                roleType = type,
                items = items,
                activeCount = items.size - restricted,
                restrictedCount = restricted
            )
        }
    }

    private fun sectionSortOrder(secKey: String, rawLabel: String?): Int {
        return when {
            secKey == SECTION_UNSPECIFIED -> Int.MAX_VALUE
            secKey == "ALL" -> 0
            else -> {
                val num = ArabicNormalizer.extractSectionNumber(rawLabel ?: secKey)
                num ?: (10_000 + secKey.hashCode().and(0x0FFF))
            }
        }
    }

    private fun yearSortOrder(rawYear: String?): Int {
        if (rawYear.isNullOrBlank()) return Int.MAX_VALUE
        val norm = ArabicNormalizer.normalizeArabicName(rawYear)
        return when {
            ArabicNormalizer.isYearOneLabel(rawYear) -> 1
            norm.contains("الثاني") || norm.contains("year 2") || norm.contains("2nd") -> 2
            norm.contains("الثالث") || norm.contains("year 3") || norm.contains("3rd") -> 3
            norm.contains("الرابع") || norm.contains("year 4") || norm.contains("4th") -> 4
            norm.contains("الخامس") || norm.contains("year 5") -> 5
            else -> 100
        }
    }
}
