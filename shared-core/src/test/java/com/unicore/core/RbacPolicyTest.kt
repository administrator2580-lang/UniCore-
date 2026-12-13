package com.unicore.core

import com.example.data.model.UserRole
import com.unicore.core.rbac.AppTarget
import com.unicore.core.rbac.UniCoreRbac
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RbacPolicyTest {

    @Test
    fun parseRole_normalizesAllFourCanonicalRolesAndAliases() {
        assertEquals(UserRole.STUDENT, UniCoreRbac.parseRole("student"))
        assertEquals(UserRole.STUDENT, UniCoreRbac.parseRole(" STUDENT "))
        assertEquals(UserRole.STUDENT, UniCoreRbac.parseRole(null))
        assertEquals(UserRole.STUDENT, UniCoreRbac.parseRole("unknown_role"))

        assertEquals(UserRole.DOCTOR, UniCoreRbac.parseRole("ta"))
        assertEquals(UserRole.DOCTOR, UniCoreRbac.parseRole("TA"))
        assertEquals(UserRole.DOCTOR, UniCoreRbac.parseRole("instructor"))
        assertEquals(UserRole.DOCTOR, UniCoreRbac.parseRole("INSTRUCTOR"))
        assertEquals(UserRole.DOCTOR, UniCoreRbac.parseRole("doctor"))
        assertEquals(UserRole.DOCTOR, UniCoreRbac.parseRole("teaching-assistant"))

        assertEquals(UserRole.ADMIN, UniCoreRbac.parseRole("admin"))
        assertEquals(UserRole.ADMIN, UniCoreRbac.parseRole(" ADMIN "))

        assertEquals(UserRole.SUPER_ADMIN, UniCoreRbac.parseRole("super_admin"))
        assertEquals(UserRole.SUPER_ADMIN, UniCoreRbac.parseRole("super-admin"))
        assertEquals(UserRole.SUPER_ADMIN, UniCoreRbac.parseRole("SUPERADMIN"))
    }

    @Test
    fun canonicalKey_andTargetApp_alignWithDualAppSplit() {
        assertEquals("student", UniCoreRbac.canonicalKey(UserRole.STUDENT))
        assertEquals("ta", UniCoreRbac.canonicalKey(UserRole.DOCTOR))
        assertEquals("admin", UniCoreRbac.canonicalKey(UserRole.ADMIN))
        assertEquals("super_admin", UniCoreRbac.canonicalKey(UserRole.SUPER_ADMIN))

        assertEquals(AppTarget.STUDENT_INSTRUCTOR_APP, UniCoreRbac.targetAppFor(UserRole.STUDENT))
        assertEquals(AppTarget.STUDENT_INSTRUCTOR_APP, UniCoreRbac.targetAppFor(UserRole.DOCTOR))
        assertEquals(AppTarget.ADMIN_GOVERNANCE_APP, UniCoreRbac.targetAppFor(UserRole.ADMIN))
        assertEquals(AppTarget.ADMIN_GOVERNANCE_APP, UniCoreRbac.targetAppFor(UserRole.SUPER_ADMIN))
    }

    @Test
    fun capabilitiesFor_enforcesStrictFourTierRbacBoundaries() {
        val student = UniCoreRbac.capabilitiesFor(UserRole.STUDENT)
        assertTrue(student.canAccessStudentApp)
        assertFalse(student.canAccessAdminApp)
        assertFalse(student.canManageAcademicContent)
        assertFalse(student.canHostLiveLecture)
        assertFalse(student.canHostQrAttendance)
        assertFalse(student.canManageTimetable)
        assertFalse(student.canManageRoster)
        assertFalse(student.canManageSections)
        assertFalse(student.canManageRolesAndInvites)
        assertFalse(student.canEditStudentAppSettings)
        assertFalse(student.canViewAuditLogs)
        assertFalse(student.canModifyXpOrStreakDirectly)

        val ta = UniCoreRbac.capabilitiesFor(UserRole.DOCTOR)
        assertTrue(ta.canAccessStudentApp)
        assertFalse(ta.canAccessAdminApp)
        assertTrue(ta.canManageAcademicContent)
        assertTrue(ta.canHostLiveLecture)
        assertTrue(ta.canHostQrAttendance)
        assertFalse(ta.canManageTimetable)
        assertFalse(ta.canManageRoster)
        assertFalse(ta.canManageSections)
        assertFalse(ta.canManageRolesAndInvites)
        assertFalse(ta.canBanStudents)
        assertFalse(ta.canEditStudentAppSettings)
        assertFalse(ta.canEditQuotaAndSecuritySettings)
        assertFalse(ta.canViewAuditLogs)
        assertFalse(ta.canModifyXpOrStreakDirectly)

        val admin = UniCoreRbac.capabilitiesFor(UserRole.ADMIN)
        assertTrue(admin.canAccessStudentApp)
        assertTrue(admin.canAccessAdminApp)
        assertTrue(admin.canManageAcademicContent)
        assertTrue(admin.canManageTimetable)
        assertFalse(admin.canDeleteTimetable)
        assertTrue(admin.canManageRoster)
        assertFalse(admin.canClearAllRoster)
        assertFalse(admin.canManageSections)
        assertFalse(admin.canManageRolesAndInvites)
        assertTrue(admin.canBanStudents)
        assertFalse(admin.canEditStudentAppSettings)
        assertFalse(admin.canEditQuotaAndSecuritySettings)
        assertFalse(admin.canViewAuditLogs)
        assertFalse(admin.canRunSecurityDiagnostics)
        assertFalse(admin.canModifyXpOrStreakDirectly)

        val superAdmin = UniCoreRbac.capabilitiesFor(UserRole.SUPER_ADMIN)
        assertTrue(superAdmin.canAccessStudentApp)
        assertTrue(superAdmin.canAccessAdminApp)
        assertTrue(superAdmin.canManageAcademicContent)
        assertTrue(superAdmin.canManageTimetable)
        assertTrue(superAdmin.canDeleteTimetable)
        assertTrue(superAdmin.canManageRoster)
        assertTrue(superAdmin.canClearAllRoster)
        assertTrue(superAdmin.canManageSections)
        assertTrue(superAdmin.canManageRolesAndInvites)
        assertTrue(superAdmin.canBanStudents)
        assertTrue(superAdmin.canEditStudentAppSettings)
        assertTrue(superAdmin.canEditQuotaAndSecuritySettings)
        assertTrue(superAdmin.canViewAuditLogs)
        assertTrue(superAdmin.canRunSecurityDiagnostics)
        assertFalse(superAdmin.canModifyXpOrStreakDirectly)
    }

    @Test
    fun firestoreSchemaContract_constantsMatchRulesCollectionsAndFields() {
        assertEquals("users", UniCoreRbac.Collections.USERS)
        assertEquals("student_roster", UniCoreRbac.Collections.STUDENT_ROSTER)
        assertEquals("schedule_timetables", UniCoreRbac.Collections.SCHEDULE_TIMETABLES)
        assertEquals("academic_sections", UniCoreRbac.Collections.ACADEMIC_SECTIONS)
        assertEquals("system_settings", UniCoreRbac.Collections.SYSTEM_SETTINGS)
        assertEquals("audit_logs", UniCoreRbac.Collections.AUDIT_LOGS)

        assertEquals("role", UniCoreRbac.Fields.ROLE)
        assertEquals("section", UniCoreRbac.Fields.SECTION)
        assertEquals("studentCode", UniCoreRbac.Fields.STUDENT_CODE)
        assertEquals("totalXp", UniCoreRbac.Fields.TOTAL_XP)
        assertEquals("streakCount", UniCoreRbac.Fields.STREAK_COUNT)
        assertEquals("xp", UniCoreRbac.Fields.XP_LEGACY)
        assertEquals("streak", UniCoreRbac.Fields.STREAK_LEGACY)
    }
}
