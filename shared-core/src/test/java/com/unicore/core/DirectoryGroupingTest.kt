package com.unicore.core

import com.example.data.model.RoleInvite
import com.example.data.model.StudentRosterEntry
import com.example.data.model.UserProfile
import com.unicore.core.directory.DirectoryGrouping
import com.unicore.core.directory.RoleFolderType
import com.unicore.core.directory.RosterClaimFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryGroupingTest {

    @Test
    fun `groupRosterByDeptAndYear builds sorted folders with unspecified bucket last`() {
        val entries = listOf(
            StudentRosterEntry(
                studentCode = "2026003",
                studentName = "أحمد علي",
                departmentName = "طاقة متجددة",
                academicYear = "الفرقة الأولى",
                sectionName = "سكشن 2",
                claimedByUid = null
            ),
            StudentRosterEntry(
                studentCode = "2026001",
                studentName = "سارة محمود",
                departmentName = "طاقة متجددة",
                academicYear = "الفرقة الأولى",
                sectionName = "سيكشن 1",
                claimedByUid = "uid_sara"
            ),
            StudentRosterEntry(
                studentCode = "2026002",
                studentName = "محمود حسن",
                departmentName = "طاقة متجددة",
                academicYear = "الفرقة الثانية",
                sectionName = "سكشن 1",
                claimedByUid = "uid_mahmoud"
            ),
            StudentRosterEntry(
                studentCode = "2026099",
                studentName = "طالب غير محدد",
                departmentName = null,
                academicYear = null,
                sectionName = null,
                claimedByUid = null
            )
        )

        val folders = DirectoryGrouping.groupRosterByDeptAndYear(entries)
        assertEquals(3, folders.size)

        // First two are specified folders ordered by department + year ordinal
        assertFalse(folders[0].isUnspecified)
        assertEquals("طاقة متجددة", folders[0].departmentName)
        assertEquals("الفرقة الأولى", folders[0].academicYear)
        assertEquals(2, folders[0].totalCount)
        assertEquals(1, folders[0].claimedCount)
        assertEquals(1, folders[0].unclaimedCount)
        assertEquals(listOf("sec_1", "sec_2"), folders[0].sectionOptions.map { it.key })

        assertEquals("الفرقة الثانية", folders[1].academicYear)
        assertEquals(1, folders[1].totalCount)

        // Last bucket is unspecified dept/year
        assertTrue(folders[2].isUnspecified)
        assertEquals(DirectoryGrouping.UNSPECIFIED_FOLDER_KEY, folders[2].folderKey)
        assertEquals(1, folders[2].totalCount)
        assertEquals(listOf(DirectoryGrouping.SECTION_UNSPECIFIED), folders[2].sectionOptions.map { it.key })
    }

    @Test
    fun `filterRosterFolderEntries combines section and claim status accurately`() {
        val entries = listOf(
            StudentRosterEntry(studentCode = "101", studentName = "A", sectionName = "سكشن 1", claimedByUid = "u1"),
            StudentRosterEntry(studentCode = "102", studentName = "B", sectionName = "سيكشن 1", claimedByUid = null),
            StudentRosterEntry(studentCode = "103", studentName = "C", sectionName = "سكشن 2", claimedByUid = "u3")
        )

        val (totalSec1, claimedSec1, unclaimedSec1) = DirectoryGrouping.computeClaimCountsForSection(entries, "sec_1")
        assertEquals(2, totalSec1)
        assertEquals(1, claimedSec1)
        assertEquals(1, unclaimedSec1)

        val sec1Unclaimed = DirectoryGrouping.filterRosterFolderEntries(
            entries = entries,
            sectionKey = "sec_1",
            claimFilter = RosterClaimFilter.UNCLAIMED
        )
        assertEquals(listOf("102"), sec1Unclaimed.map { it.studentCode })

        val sec2Claimed = DirectoryGrouping.filterRosterFolderEntries(
            entries = entries,
            sectionKey = "sec_2",
            claimFilter = RosterClaimFilter.CLAIMED
        )
        assertEquals(listOf("103"), sec2Claimed.map { it.studentCode })
    }

    @Test
    fun `groupUsersByRoleFolder separates four roles cleanly and supports name and email search`() {
        val users = listOf(
            UserProfile(userId = "sa1", displayName = "Fathy Super", role = "super_admin"),
            UserProfile(userId = "ad1", displayName = "Mona Admin", role = "admin"),
            UserProfile(userId = "ta1", displayName = "Dr. Omar", role = "ta"),
            UserProfile(userId = "doc2", displayName = "Eng. Kareem", role = "instructor", accountDisabled = true),
            UserProfile(userId = "st1", displayName = "Youssef Student", role = "student", studentCode = "2026555")
        )
        val invites = listOf(
            RoleInvite(
                email = "omar.ta@unicore.edu",
                displayNameHint = "Dr. Omar",
                assignedRole = "DOCTOR",
                status = "CLAIMED",
                claimedByUid = "ta1"
            ),
            RoleInvite(
                email = "pending.admin@unicore.edu",
                displayNameHint = "Pending Admin",
                assignedRole = "ADMIN",
                status = "PENDING"
            )
        )

        val allFolders = DirectoryGrouping.groupUsersByRoleFolder(users, invites, "")
        assertEquals(
            listOf(RoleFolderType.SUPER_ADMIN, RoleFolderType.ADMIN, RoleFolderType.DOCTOR_TA, RoleFolderType.STUDENT),
            allFolders.map { it.roleType }
        )
        assertEquals(1, allFolders[0].totalCount)
        assertEquals(1, allFolders[1].totalCount)
        assertEquals(2, allFolders[2].totalCount)
        assertEquals(1, allFolders[2].activeCount)
        assertEquals(1, allFolders[2].restrictedCount)
        assertEquals(1, allFolders[3].totalCount)

        // Search by matched claimed invite email opens only matching Doctor/TA folder item
        val emailSearchFolders = DirectoryGrouping.groupUsersByRoleFolder(users, invites, "omar.ta@")
        assertEquals(0, emailSearchFolders[0].totalCount)
        assertEquals(0, emailSearchFolders[1].totalCount)
        assertEquals(1, emailSearchFolders[2].totalCount)
        assertEquals("ta1", emailSearchFolders[2].items.single().user.userId)
        assertEquals(0, emailSearchFolders[3].totalCount)

        // Pending invite search matches by email
        val filteredInvites = DirectoryGrouping.filterInvites(invites, "pending.admin@")
        assertEquals(1, filteredInvites.size)
        assertEquals("pending.admin@unicore.edu", filteredInvites.single().email)
    }
}
