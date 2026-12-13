package com.example.data.repository

import android.content.Context
import com.example.data.OperationType
import com.example.data.cache.UniCoreCacheManager
import com.example.data.handleFirestoreError
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.AdminRecord
import com.example.data.model.AuditLog
import com.example.data.model.AuditSeverity
import com.example.data.model.DriveFolderLink
import com.example.data.model.NotificationCategory
import com.example.data.model.RoleInvite
import com.example.data.model.SectionMessageType
import com.example.data.model.StudentRosterEntry
import com.example.data.model.StudyChatMessage
import com.example.data.model.SupportChannel
import com.example.data.model.SupportMessage
import com.example.data.model.SystemSettings
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.security.FirestoreQuotaTracker
import com.example.security.ImageAttachmentHelper
import com.example.security.InputValidator
import com.example.security.ProfanityFilter
import com.example.security.UserValidationException
import com.example.util.ArabicNormalizer
import com.example.util.ImportedRosterRow
import com.example.util.XlsxHelper
import kotlinx.coroutines.flow.combine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class UniCoreGovernanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) {
    private val emailRegex = Regex("^[a-z0-9_.+-]+@[a-z0-9.-]+\\.[a-z]{2,}$")
    private val _settingsRefreshTick = MutableStateFlow(0L)
    private val _departmentsRefreshTick = MutableStateFlow(0L)
    private val _sectionsRefreshTick = MutableStateFlow(0L)

    fun refreshReferenceCaches() {
        appContext?.let { ctx ->
            UniCoreCacheManager.invalidateSystemSettingsSnapshot(ctx)
            UniCoreCacheManager.invalidateDepartmentsSnapshot(ctx)
            UniCoreCacheManager.invalidateAcademicSectionsSnapshot(ctx)
        }
        _settingsRefreshTick.value += 1L
        _departmentsRefreshTick.value += 1L
        _sectionsRefreshTick.value += 1L
    }

    private fun countBillableChanges(snap: QuerySnapshot): Int =
        snap.documentChanges.count {
            it.type == DocumentChange.Type.ADDED || it.type == DocumentChange.Type.MODIFIED
        }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in before accessing governance endpoints.")
    }

    fun observeSystemSettings(): Flow<SystemSettings> = _settingsRefreshTick.flatMapLatest {
        flow {
            val uid = requireUserId()
            val path = "system_settings/global"
            val cached = appContext?.let { UniCoreCacheManager.loadSystemSettingsSnapshot(it) }
            if (cached != null) {
                emit(cached)
                return@flow
            }
            try {
                val ref = db.collection("system_settings").document("global")
                val snap = runCatching { ref.get(Source.SERVER).await() }
                    .getOrElse { ref.get().await() }
                FirestoreQuotaTracker.recordRead("system_settings", if (snap.exists()) 1L else 0L, snap.metadata.isFromCache)
                val settings = snap.toObject(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: SystemSettings()
                appContext?.let { ctx -> UniCoreCacheManager.saveSystemSettingsSnapshot(ctx, settings) }
                emit(settings)
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                unwrapAndLog(error, OperationType.GET, path, uid)
                emit(SystemSettings())
            }
        }
    }

    suspend fun fetchPublicGlobalSettings(): SystemSettings? {
        return try {
            val snap = db.collection("system_settings").document("global").get().await()
            FirestoreQuotaTracker.recordRead("system_settings", if (snap.exists()) 1L else 0L, snap.metadata.isFromCache)
            snap.toObject(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection(path)
                .limit(150)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<UserProfile> { it.role }.thenBy { it.displayName.lowercase(Locale.ROOT) })
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeRoleInvites(): Flow<List<RoleInvite>> = flow {
        val uid = requireUserId()
        val path = "role_invites"
        emitAll(
            db.collection(path)
                .limit(100)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(RoleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAdmins(): Flow<List<AdminRecord>> = flow {
        val uid = requireUserId()
        val path = "admins"
        emitAll(
            db.collection(path)
                .limit(50)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeNotifications(
        isAdmin: Boolean,
        studentYear: String = ""
    ): Flow<List<UniNotification>> = flow {
        val uid = requireUserId()
        val path = "notifications"
        val cleanYear = studentYear.trim()
        val notificationsFlow: Flow<List<UniNotification>> = if (isAdmin) {
            db.collection(path).limit(100).snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(UniNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        } else {
            val sharedQuery = if (cleanYear.isNotBlank()) {
                db.collection(path)
                    .whereEqualTo("targetUid", "ALL")
                    .whereIn("targetYear", listOf("ALL", cleanYear))
                    .limit(60)
            } else {
                db.collection(path)
                    .whereEqualTo("targetUid", "ALL")
                    .whereEqualTo("targetYear", "ALL")
                    .limit(60)
            }
            val sharedFlow = sharedQuery.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(UniNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            val personalFlow = db.collection(path)
                .whereEqualTo("targetUid", uid)
                .limit(40)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(UniNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            combine(sharedFlow, personalFlow) { shared, personal ->
                (shared + personal).distinctBy { it.id }
            }
        }
        emitAll(
            notificationsFlow
                .map { list ->
                    list.sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = flow {
        val uid = requireUserId()
        val path = "audit_logs"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeDriveFolders(
        isAdmin: Boolean = false,
        studentYear: String = ""
    ): Flow<List<DriveFolderLink>> = flow {
        val uid = requireUserId()
        val path = "drive_folders"
        val cleanYear = studentYear.trim()
        val query = when {
            isAdmin -> db.collection(path).limit(100)
            cleanYear.isNotBlank() -> db.collection(path).whereIn("academicYear", listOf("ALL", cleanYear)).limit(100)
            else -> db.collection(path).whereEqualTo("academicYear", "ALL").limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(DriveFolderLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeDepartments(): Flow<List<AcademicDepartment>> = _departmentsRefreshTick.flatMapLatest {
        flow {
            val uid = requireUserId()
            val path = "departments"
            val cached = appContext?.let { UniCoreCacheManager.loadDepartmentsSnapshot(it) }
            if (cached != null) {
                emit(cached)
                return@flow
            }
            try {
                val query = db.collection(path).limit(50)
                val snap = runCatching { query.get(Source.SERVER).await() }
                    .getOrElse { query.get().await() }
                FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
                val list = snap.toObjects(AcademicDepartment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                appContext?.let { ctx -> UniCoreCacheManager.saveDepartmentsSnapshot(ctx, list) }
                emit(list)
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                unwrapAndLog(error, OperationType.LIST, path, uid)
                throw error
            }
        }
    }

    fun observeAcademicSections(): Flow<List<AcademicSection>> = _sectionsRefreshTick.flatMapLatest {
        flow {
            val uid = requireUserId()
            val path = "academic_sections"
            val cached = appContext?.let { UniCoreCacheManager.loadAcademicSectionsSnapshot(it) }
            if (cached != null) {
                emit(cached)
                return@flow
            }
            try {
                val query = db.collection(path).limit(80)
                val snap = runCatching { query.get(Source.SERVER).await() }
                    .getOrElse { query.get().await() }
                FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
                val list = snap.toObjects(AcademicSection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
                appContext?.let { ctx -> UniCoreCacheManager.saveAcademicSectionsSnapshot(ctx, list) }
                emit(list)
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                unwrapAndLog(error, OperationType.LIST, path, uid)
                throw error
            }
        }
    }

    fun observeSupportMessages(role: UserRole): Flow<List<SupportMessage>> = flow {
        val uid = requireUserId()
        val path = "support_messages"
        val messagesFlow: Flow<List<SupportMessage>> = when (role) {
            UserRole.SUPER_ADMIN -> {
                db.collection(path).limit(100).snapshots()
                    .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                    .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                    .map { snap ->
                        FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                        snap.toObjects(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }
            UserRole.ADMIN -> {
                val studentTicketsFlow = db.collection(path)
                    .whereEqualTo("channel", SupportChannel.STUDENT_TO_ADMIN.name)
                    .limit(80)
                    .snapshots()
                    .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                    .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                    .map { snap ->
                        FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                        snap.toObjects(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                val ownAdminTicketsFlow = db.collection(path)
                    .whereEqualTo("senderUid", uid)
                    .limit(40)
                    .snapshots()
                    .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                    .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                    .map { snap ->
                        FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                        snap.toObjects(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                combine(studentTicketsFlow, ownAdminTicketsFlow) { studentList, ownList ->
                    (studentList + ownList).distinctBy { it.id }
                }
            }
            UserRole.DOCTOR, UserRole.STUDENT -> {
                db.collection(path)
                    .whereEqualTo("senderUid", uid)
                    .limit(60)
                    .snapshots()
                    .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                    .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                    .map { snap ->
                        FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                        snap.toObjects(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }
        }

        emitAll(
            messagesFlow
                .map { list ->
                    list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun inviteAccountByEmail(
        rawEmail: String,
        rawNameHint: String,
        assignedRole: UserRole,
        assignedDepartmentIds: List<String> = emptyList(),
        assignedYears: List<String> = emptyList(),
        assignedCourseIds: List<String> = emptyList()
    ): Result<Unit> {
        val email = rawEmail.trim().lowercase(Locale.ROOT)
        if (email.length !in 3..120 || !emailRegex.matches(email)) {
            return Result.failure(UserValidationException("Enter a valid Google email address."))
        }
        val cleanHint = when (val r = InputValidator.validateBoundedText(rawNameHint, "Name", 2, 60)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }

        val docPath = "role_invites/$email"
        return try {
            val uid = requireUserId()
            val inviterLabel = InputValidator.sanitizeText(
                auth.currentUser?.displayName ?: auth.currentUser?.email ?: uid
            ).take(80).ifBlank { uid }.let { if (it.length < 2) "Admin" else it }

            val cleanDepts = assignedDepartmentIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(30)
            val cleanYears = assignedYears.map { InputValidator.sanitizeText(it).take(40) }.filter { it.isNotBlank() }.distinct().take(20)
            val cleanCourses = assignedCourseIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(60)

            val payload = mutableMapOf<String, Any>(
                "email" to email,
                "displayNameHint" to cleanHint,
                "assignedRole" to assignedRole.name,
                "invitedBy" to uid,
                "invitedByLabel" to inviterLabel,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (assignedRole == UserRole.DOCTOR) {
                payload["assignedDepartmentIds"] = cleanDepts
                payload["assignedYears"] = cleanYears
                payload["assignedCourseIds"] = cleanCourses
            }

            db.collection("role_invites").document(email).set(payload).await()

            logAuditEvent(
                action = "ACCOUNT_INVITED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Pre-registered ${assignedRole.name} account invite."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeInvite(emailKey: String): Result<Unit> {
        val docPath = "role_invites/$emailKey"
        return try {
            requireUserId()
            db.collection("role_invites").document(emailKey).delete().await()
            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Removed account invite."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun promoteUserToAdmin(targetUser: UserProfile): Result<Unit> {
        val targetUid = targetUser.userId
        val cleanUid = when (val r = InputValidator.validateId(targetUid)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val adminPath = "admins/$cleanUid"
        return try {
            val uid = requireUserId()
            val piiEmail = runCatching {
                db.collection("users").document(cleanUid).collection("private").document("pii").get().await()
                    .getString("email")
            }.getOrNull()?.takeIf { it.length in 3..120 } ?: "${cleanUid.take(12)}@unicore.edu"

            db.collection("admins").document(cleanUid).set(
                mapOf(
                    "userId" to cleanUid,
                    "email" to piiEmail,
                    "grantedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("users").document(cleanUid).update(
                mapOf(
                    "role" to UserRole.ADMIN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.HIGH,
                targetPath = adminPath,
                details = "Super Admin promoted ${targetUser.displayName} to ADMIN."
            )
            sendNotification(
                title = "Admin Access Granted",
                body = "Your UniCore account has been promoted to Admin.",
                category = NotificationCategory.ROLE,
                targetUid = cleanUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, adminPath)
            Result.failure(e)
        }
    }

    suspend fun demoteAdminToStudent(targetUid: String): Result<Unit> {
        val docPath = "admins/$targetUid"
        return try {
            requireUserId()
            db.collection("admins").document(targetUid).delete().await()
            runCatching {
                db.collection("users").document(targetUid).update(
                    mapOf(
                        "role" to UserRole.STUDENT.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Super Admin changed role of $targetUid to STUDENT."
            )
            sendNotification(
                title = "Role Updated",
                body = "Your UniCore role has been updated to Student.",
                category = NotificationCategory.ROLE,
                targetUid = targetUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun promoteUserToDoctor(
        targetUser: UserProfile,
        assignedDepartmentIds: List<String>,
        assignedYears: List<String>,
        assignedCourseIds: List<String> = emptyList()
    ): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val doctorPath = "doctors/$cleanUid"
        return try {
            val uid = requireUserId()
            val cleanDepts = assignedDepartmentIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(30)
            val cleanYears = assignedYears.map { InputValidator.sanitizeText(it).take(40) }.filter { it.isNotBlank() }.distinct().take(20)
            val cleanCourses = assignedCourseIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(60)
            val piiEmail = runCatching {
                db.collection("users").document(cleanUid).collection("private").document("pii").get().await()
                    .getString("email")
            }.getOrNull()?.takeIf { it.length in 3..120 } ?: "${cleanUid.take(12)}@unicore.edu"

            db.collection("doctors").document(cleanUid).set(
                mapOf(
                    "userId" to cleanUid,
                    "email" to piiEmail,
                    "grantedBy" to uid,
                    "assignedDepartmentIds" to cleanDepts,
                    "assignedYears" to cleanYears,
                    "assignedCourseIds" to cleanCourses,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("users").document(cleanUid).update(
                mapOf(
                    "role" to UserRole.DOCTOR.name,
                    "assignedDepartmentIds" to cleanDepts,
                    "assignedYears" to cleanYears,
                    "assignedCourseIds" to cleanCourses,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.HIGH,
                targetPath = doctorPath,
                details = "Assigned DOCTOR role & scope to ${targetUser.displayName}."
            )
            sendNotification(
                title = "Doctor Access Granted",
                body = "Your UniCore account now has Doctor teaching access for assigned classes.",
                category = NotificationCategory.ROLE,
                targetUid = cleanUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, doctorPath)
            Result.failure(e)
        }
    }

    suspend fun updateDoctorScope(
        targetUser: UserProfile,
        assignedDepartmentIds: List<String>,
        assignedYears: List<String>,
        assignedCourseIds: List<String> = emptyList()
    ): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val doctorPath = "doctors/$cleanUid"
        return try {
            val uid = requireUserId()
            val cleanDepts = assignedDepartmentIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(30)
            val cleanYears = assignedYears.map { InputValidator.sanitizeText(it).take(40) }.filter { it.isNotBlank() }.distinct().take(20)
            val cleanCourses = assignedCourseIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(60)

            val docRef = db.collection("doctors").document(cleanUid)
            val existingDoc = runCatching { docRef.get().await() }.getOrNull()
            if (existingDoc != null && existingDoc.exists()) {
                docRef.update(
                    mapOf(
                        "assignedDepartmentIds" to cleanDepts,
                        "assignedYears" to cleanYears,
                        "assignedCourseIds" to cleanCourses,
                        "grantedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val piiEmail = runCatching {
                    db.collection("users").document(cleanUid).collection("private").document("pii").get().await()
                        .getString("email")
                }.getOrNull()?.takeIf { it.length in 3..120 } ?: "${cleanUid.take(12)}@unicore.edu"
                docRef.set(
                    mapOf(
                        "userId" to cleanUid,
                        "email" to piiEmail,
                        "grantedBy" to uid,
                        "assignedDepartmentIds" to cleanDepts,
                        "assignedYears" to cleanYears,
                        "assignedCourseIds" to cleanCourses,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("users").document(cleanUid).update(
                mapOf(
                    "role" to UserRole.DOCTOR.name,
                    "assignedDepartmentIds" to cleanDepts,
                    "assignedYears" to cleanYears,
                    "assignedCourseIds" to cleanCourses,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.INFO,
                targetPath = doctorPath,
                details = "Updated Doctor scope for ${targetUser.displayName}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, doctorPath)
            Result.failure(e)
        }
    }

    suspend fun demoteDoctorToStudent(targetUid: String): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUid)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "doctors/$cleanUid"
        return try {
            requireUserId()
            runCatching { db.collection("doctors").document(cleanUid).delete().await() }
            db.collection("users").document(cleanUid).update(
                mapOf(
                    "role" to UserRole.STUDENT.name,
                    "assignedDepartmentIds" to emptyList<String>(),
                    "assignedYears" to emptyList<String>(),
                    "assignedCourseIds" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Updated Doctor $cleanUid back to STUDENT."
            )
            sendNotification(
                title = "Role Updated",
                body = "Your UniCore role has been updated to Student.",
                category = NotificationCategory.ROLE,
                targetUid = cleanUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun promoteUserToSuperAdmin(targetUser: UserProfile): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val superPath = "super_admins/$cleanUid"
        return try {
            requireUserId()
            val piiEmail = runCatching {
                db.collection("users").document(cleanUid).collection("private").document("pii").get().await()
                    .getString("email")
            }.getOrNull()?.takeIf { it.length in 3..120 } ?: "${cleanUid.take(12)}@unicore.edu"

            db.collection("super_admins").document(cleanUid).set(
                mapOf(
                    "userId" to cleanUid,
                    "email" to piiEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                db.collection("admins").document(cleanUid).delete().await()
            }

            db.collection("users").document(cleanUid).update(
                mapOf(
                    "role" to UserRole.SUPER_ADMIN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditEvent(
                action = "SUPER_ADMIN_GRANTED",
                severity = AuditSeverity.HIGH,
                targetPath = superPath,
                details = "Super Admin granted SUPER_ADMIN role to ${targetUser.displayName}."
            )
            sendNotification(
                title = "Super Admin Access Granted",
                body = "Your UniCore account has been promoted to Super Admin.",
                category = NotificationCategory.ROLE,
                targetUid = cleanUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, superPath)
            Result.failure(e)
        }
    }

    suspend fun demoteSuperAdminToAdmin(targetUid: String): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUid)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val superPath = "super_admins/$cleanUid"
        return try {
            val actorUid = requireUserId()
            if (cleanUid == actorUid) {
                return Result.failure(UserValidationException("You cannot demote your own Super Admin account."))
            }
            val piiEmail = runCatching {
                db.collection("users").document(cleanUid).collection("private").document("pii").get().await()
                    .getString("email")
            }.getOrNull()?.takeIf { it.length in 3..120 } ?: "${cleanUid.take(12)}@unicore.edu"

            db.collection("super_admins").document(cleanUid).delete().await()

            db.collection("admins").document(cleanUid).set(
                mapOf(
                    "userId" to cleanUid,
                    "email" to piiEmail,
                    "grantedBy" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                db.collection("users").document(cleanUid).update(
                    mapOf(
                        "role" to UserRole.ADMIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            logAuditEvent(
                action = "ROLE_CHANGED",
                severity = AuditSeverity.HIGH,
                targetPath = superPath,
                details = "Super Admin changed $cleanUid from SUPER_ADMIN to ADMIN."
            )
            sendNotification(
                title = "Role Updated",
                body = "Your UniCore role has been updated to Admin.",
                category = NotificationCategory.ROLE,
                targetUid = cleanUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, superPath)
            Result.failure(e)
        }
    }

    suspend fun setUserAccountDisabled(targetUser: UserProfile, disabled: Boolean): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "users/$cleanUid"
        return try {
            val actorUid = requireUserId()
            if (cleanUid == actorUid) {
                return Result.failure(UserValidationException("You cannot disable your own Super Admin account."))
            }
            db.collection("users").document(cleanUid).update(
                mapOf(
                    "accountDisabled" to disabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditEvent(
                action = "ACCOUNT_STATUS_CHANGED",
                severity = if (disabled) AuditSeverity.HIGH else AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin ${if (disabled) "disabled" else "re-enabled"} account ${targetUser.displayName}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setUserTimedBan(
        targetUser: UserProfile,
        durationMinutes: Long,
        reason: String
    ): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "users/$cleanUid"
        return try {
            val actorUid = requireUserId()
            if (cleanUid == actorUid) {
                return Result.failure(UserValidationException("You cannot ban your own account."))
            }
            ProfanityFilter.assertCleanText(reason)
            val cleanReason = InputValidator.sanitizeText(reason).take(200)
            val mins = durationMinutes.coerceAtLeast(0L)
            val banUntilMillis = if (mins > 0L) System.currentTimeMillis() + mins * 60_000L else 0L

            db.collection("users").document(cleanUid).update(
                mapOf(
                    "banUntilMillis" to banUntilMillis,
                    "banReason" to if (mins > 0L) cleanReason.ifBlank { "مخالفة قواعد الاستخدام" } else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditEvent(
                action = "ACCOUNT_BANNED",
                severity = if (mins > 0L) AuditSeverity.HIGH else AuditSeverity.INFO,
                targetPath = docPath,
                details = if (mins > 0L) {
                    "Banned ${targetUser.displayName} for $mins minutes (${cleanReason.ifBlank { "policy violation" }})."
                } else {
                    "Lifted temporary ban for ${targetUser.displayName}."
                }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccountAsSuperAdmin(targetUser: UserProfile): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "users/$cleanUid"
        return try {
            val actorUid = requireUserId()
            if (cleanUid == actorUid) {
                return Result.failure(UserValidationException("You cannot delete your own Super Admin account."))
            }
            runCatching { db.collection("users").document(cleanUid).collection("private").document("pii").delete().await() }
            runCatching { db.collection("admins").document(cleanUid).delete().await() }
            runCatching { db.collection("doctors").document(cleanUid).delete().await() }
            db.collection("users").document(cleanUid).delete().await()

            logAuditEvent(
                action = "USER_DELETED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Super Admin deleted user account ${targetUser.displayName}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveDepartment(
        existingDeptId: String?,
        rawName: String,
        rawYears: List<String>
    ): Result<Unit> {
        val cleanName = when (val r = InputValidator.validateBoundedText(rawName, "Department name", 2, 80)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanYears = rawYears
            .map { InputValidator.sanitizeText(it).take(40) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(12)
        if (cleanYears.isEmpty()) {
            return Result.failure(UserValidationException("Provide at least 1 study year or level."))
        }
        val deptId = existingDeptId?.takeIf { it.isNotBlank() }
            ?: "dept_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docPath = "departments/$deptId"
        return try {
            val uid = requireUserId()
            if (existingDeptId.isNullOrBlank()) {
                db.collection("departments").document(deptId).set(
                    mapOf(
                        "name" to cleanName,
                        "years" to cleanYears,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("departments").document(deptId).update(
                    mapOf(
                        "name" to cleanName,
                        "years" to cleanYears,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditEvent(
                action = "DEPARTMENT_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "${if (existingDeptId.isNullOrBlank()) "Created" else "Updated"} department '$cleanName' (${cleanYears.size} levels)."
            )
            appContext?.let { UniCoreCacheManager.invalidateDepartmentsSnapshot(it) }
            _departmentsRefreshTick.value += 1L
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingDeptId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDepartment(deptId: String): Result<Unit> {
        val cleanId = when (val r = InputValidator.validateId(deptId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "departments/$cleanId"
        return try {
            requireUserId()
            db.collection("departments").document(cleanId).delete().await()
            logAuditEvent(
                action = "DEPARTMENT_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Deleted academic department."
            )
            appContext?.let { UniCoreCacheManager.invalidateDepartmentsSnapshot(it) }
            _departmentsRefreshTick.value += 1L
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertAcademicSection(
        existingSectionId: String?,
        rawName: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        orderIndex: Long = 0L
    ): Result<Unit> {
        val cleanName = when (val r = InputValidator.validateBoundedText(rawName, "Section name", 1, 40)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val sectionKey = ArabicNormalizer.normalizeSectionKey(cleanName)
        if (sectionKey == "ALL") {
            return Result.failure(UserValidationException("لا يمكن تسمية السكشن بـ ALL أو الكل."))
        }
        val safeId = existingSectionId?.trim()?.takeIf { it.isNotBlank() }?.let {
            when (val r = InputValidator.validateId(it)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
        } ?: "sec_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docPath = "academic_sections/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("academic_sections").document(safeId)
            val safeYear = academicYear?.let { InputValidator.sanitizeText(it).take(40) }?.takeIf { it.isNotBlank() } ?: "ALL"
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "sectionKey" to sectionKey,
                "academicYear" to safeYear,
                "orderIndex" to orderIndex.coerceIn(0L, 1000L),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId.trim().take(128)
            if (!departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            if (existingSectionId.isNullOrBlank()) {
                payload["createdBy"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                if (departmentId.isNullOrBlank()) payload["departmentId"] = FieldValue.delete()
                if (departmentName.isNullOrBlank()) payload["departmentName"] = FieldValue.delete()
                ref.update(payload).await()
            }
            logAuditEvent(
                action = "SECTION_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "${if (existingSectionId.isNullOrBlank()) "Added" else "Updated"} section '$cleanName' ($sectionKey)."
            )
            appContext?.let { UniCoreCacheManager.invalidateAcademicSectionsSnapshot(it) }
            _sectionsRefreshTick.value += 1L
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingSectionId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAcademicSection(sectionId: String): Result<Unit> {
        val cleanId = when (val r = InputValidator.validateId(sectionId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "academic_sections/$cleanId"
        return try {
            requireUserId()
            db.collection("academic_sections").document(cleanId).delete().await()
            logAuditEvent(
                action = "SECTION_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin deleted academic section."
            )
            appContext?.let { UniCoreCacheManager.invalidateAcademicSectionsSnapshot(it) }
            _sectionsRefreshTick.value += 1L
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun linkDriveFolder(
        rawTitle: String,
        rawUrl: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ): Result<Unit> {
        val cleanTitle = when (val r = InputValidator.validateBoundedText(rawTitle, "Folder title", 2, 100)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val (folderId, canonicalUrl) = when (val r = InputValidator.extractGoogleDriveFolder(rawUrl)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }

        val docPath = "drive_folders/$folderId"
        return try {
            val uid = requireUserId()
            val addedByName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Admin")
                .take(60)
                .ifBlank { "Admin" }
                .let { if (it.length < 2) "Admin" else it }

            val safeYear = academicYear?.let { InputValidator.sanitizeText(it).take(40) }
                ?.takeIf { it.isNotBlank() } ?: "ALL"
            val cleanSection = sectionName?.let { InputValidator.sanitizeText(it).take(40) }
                ?.takeIf { it.isNotBlank() }
            val payload = mutableMapOf<String, Any>(
                "folderId" to folderId,
                "title" to cleanTitle,
                "folderUrl" to canonicalUrl,
                "academicYear" to safeYear,
                "addedBy" to uid,
                "addedByName" to addedByName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank() && departmentName.length >= 2) {
                payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            }
            if (cleanSection != null) {
                payload["sectionName"] = cleanSection
            }

            db.collection("drive_folders").document(folderId).set(payload).await()

            logAuditEvent(
                action = "DRIVE_FOLDER_LINKED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Connected cloud storage folder '$cleanTitle'."
            )
            sendNotification(
                title = cleanTitle,
                body = "New study materials are now available in the Courses library ($cleanTitle).",
                category = NotificationCategory.COURSE,
                targetUid = "ALL",
                targetDepartmentId = departmentId,
                targetDepartmentName = departmentName,
                targetYear = safeYear,
                targetSection = cleanSection
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDriveFolder(
        existingFolderId: String,
        rawTitle: String,
        rawUrl: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ): Result<Unit> {
        val cleanOldId = when (val r = InputValidator.validateId(existingFolderId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanTitle = when (val r = InputValidator.validateBoundedText(rawTitle, "Folder title", 2, 100)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val (newFolderId, canonicalUrl) = when (val r = InputValidator.extractGoogleDriveFolder(rawUrl)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }

        if (newFolderId != cleanOldId) {
            val createRes = linkDriveFolder(cleanTitle, canonicalUrl, departmentId, departmentName, academicYear, sectionName)
            return if (createRes.isSuccess) {
                unlinkDriveFolder(cleanOldId)
            } else {
                createRes
            }
        }

        val docPath = "drive_folders/$cleanOldId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "folderUrl" to canonicalUrl,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["departmentId"] = departmentId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
            updates["departmentName"] = departmentName
                ?.takeIf { InputValidator.sanitizeText(it).length >= 2 }
                ?.let { InputValidator.sanitizeText(it).take(80) }
                ?: FieldValue.delete()
            updates["academicYear"] = academicYear
                ?.let { InputValidator.sanitizeText(it).take(40) }
                ?.takeIf { it.isNotBlank() }
                ?: "ALL"
            updates["sectionName"] = sectionName
                ?.let { InputValidator.sanitizeText(it).take(40) }
                ?.takeIf { it.isNotBlank() }
                ?: FieldValue.delete()

            db.collection("drive_folders").document(cleanOldId).update(updates).await()

            logAuditEvent(
                action = "DRIVE_FOLDER_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin updated storage folder '$cleanTitle'."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlinkDriveFolder(folderId: String): Result<Unit> {
        val cleanId = when (val r = InputValidator.validateId(folderId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "drive_folders/$cleanId"
        return try {
            requireUserId()
            db.collection("drive_folders").document(cleanId).delete().await()
            logAuditEvent(
                action = "DRIVE_FOLDER_REMOVED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin removed storage folder."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendSupportMessage(
        channel: SupportChannel,
        senderRole: UserRole,
        rawSubject: String,
        rawBody: String,
        attachment: ImageAttachmentHelper.CompressedImage? = null
    ): Result<Unit> {
        val cleanSubject = when (val r = InputValidator.validateBoundedText(rawSubject, "Subject", 2, 100)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanBody = when (val r = InputValidator.validateBoundedText(rawBody, "Message", 2, 800)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docPath = "support_messages/$msgId"
        return try {
            val uid = requireUserId()
            val senderName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "UniCore User")
                .take(60)
                .ifBlank { "UniCore User" }
                .let { if (it.length < 2) "User" else it }

            val safeSenderRole = when (senderRole) {
                UserRole.ADMIN -> UserRole.ADMIN.name
                UserRole.DOCTOR -> UserRole.DOCTOR.name
                else -> UserRole.STUDENT.name
            }
            val payload = mutableMapOf<String, Any>(
                "channel" to channel.name,
                "senderUid" to uid,
                "senderName" to senderName,
                "senderRole" to safeSenderRole,
                "subject" to cleanSubject,
                "body" to cleanBody,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (attachment != null) {
                payload["attachmentBase64"] = attachment.base64
                payload["attachmentMimeType"] = attachment.mimeType
                payload["attachmentName"] = attachment.fileName
            }

            db.collection("support_messages").document(msgId).set(payload).await()

            logAuditEvent(
                action = "SUPPORT_MESSAGE_SENT",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Support inquiry (${channel.name}): $cleanSubject"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replyToSupportMessage(
        message: SupportMessage,
        rawReply: String,
        attachment: ImageAttachmentHelper.CompressedImage? = null
    ): Result<Unit> {
        val cleanReply = when (val r = InputValidator.validateBoundedText(rawReply, "Reply", 1, 800)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "support_messages/${message.id}"
        return try {
            val uid = requireUserId()
            val replierName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Administrator")
                .take(60)
                .ifBlank { "Administrator" }
                .let { if (it.length < 2) "Admin" else it }

            val updates = mutableMapOf<String, Any>(
                "status" to "REPLIED",
                "replyText" to cleanReply,
                "repliedByUid" to uid,
                "repliedByName" to replierName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (attachment != null) {
                updates["replyAttachmentBase64"] = attachment.base64
                updates["replyAttachmentMimeType"] = attachment.mimeType
                updates["replyAttachmentName"] = attachment.fileName
            }

            db.collection("support_messages").document(message.id).update(updates).await()

            sendNotification(
                title = "Reply: ${message.subject}",
                body = "$replierName replied to your support message.",
                category = NotificationCategory.ANNOUNCEMENT,
                targetUid = message.senderUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSupportMessage(messageId: String): Result<Unit> {
        val cleanId = when (val r = InputValidator.validateId(messageId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "support_messages/$cleanId"
        return try {
            requireUserId()
            db.collection("support_messages").document(cleanId).delete().await()
            logAuditEvent(
                action = "SUPPORT_MESSAGE_DELETED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin deleted support message."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Department, Academic Year & Section Group Chat ---

    fun buildChatRoomId(
        departmentId: String?,
        yearIndex: Int?,
        sectionName: String? = null
    ): String {
        if (departmentId.isNullOrBlank() || yearIndex == null) return "general"
        val cleanDept = departmentId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)
        if (cleanDept.isBlank()) return "general"
        val base = "dept_${cleanDept}_y_$yearIndex"
        val cleanSection = sectionName?.trim()?.takeIf {
            it.isNotBlank() && !it.equals("ALL", ignoreCase = true)
        } ?: return base
        val hex = cleanSection.lowercase().toByteArray(Charsets.UTF_8)
            .take(30)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
        return "${base}_s_$hex".take(128)
    }

    fun observeChatMessages(
        roomId: String,
        isStaff: Boolean = false,
        studentYear: String = "",
        studentSection: String = ""
    ): Flow<List<StudyChatMessage>> = flow {
        val uid = requireUserId()
        val safeRoomId = if (roomId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) roomId else "general"
        val path = "chat_rooms/$safeRoomId/messages"
        val cleanYear = studentYear.trim()
        val cleanSection = studentSection.trim()
        if (!isStaff && (safeRoomId == "general" || cleanYear.isBlank() || cleanSection.isBlank())) {
            emit(emptyList())
            return@flow
        }
        val query: Query = if (isStaff) {
            db.collection("chat_rooms").document(safeRoomId).collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(80)
        } else {
            db.collection("chat_rooms").document(safeRoomId).collection("messages")
                .whereEqualTo("academicYear", cleanYear)
                .whereEqualTo("sectionName", cleanSection)
                .limit(80)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot("chat_messages", snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    val items = snap.toObjects(
                        StudyChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (isStaff) {
                        items.reversed()
                    } else {
                        items
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                            .takeLast(80)
                    }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun sendChatMessage(
        roomId: String,
        departmentName: String?,
        academicYear: String?,
        sectionName: String? = null,
        senderRole: UserRole,
        rawText: String,
        attachment: ImageAttachmentHelper.CompressedImage?
    ): Result<Unit> {
        val safeRoomId = if (roomId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) roomId else "general"
        val msgId = "chat_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docPath = "chat_rooms/$safeRoomId/messages/$msgId"
        return try {
            val uid = requireUserId()
            ProfanityFilter.assertCleanText(rawText)
            if (InputValidator.containsInjectionPayload(rawText)) {
                return Result.failure(UserValidationException("Message contains disallowed syntax."))
            }
            val cleanText = InputValidator.sanitizeText(rawText).take(800)
            if (cleanText.isBlank() && attachment == null) {
                return Result.failure(UserValidationException("Enter a message or attach an image."))
            }

            val senderName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "UniCore User")
                .take(60)
                .ifBlank { "UniCore User" }
                .let { if (it.length < 2) "User" else it }

            val payload = mutableMapOf<String, Any>(
                "roomId" to safeRoomId,
                "senderUid" to uid,
                "senderName" to senderName,
                "senderRole" to senderRole.name,
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!departmentName.isNullOrBlank()) {
                payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            }
            if (!academicYear.isNullOrBlank()) {
                payload["academicYear"] = InputValidator.sanitizeText(academicYear).take(40)
            }
            val cleanSec = sectionName?.trim()?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            payload["sectionName"] = if (cleanSec != null) {
                InputValidator.sanitizeText(cleanSec).take(40).ifBlank { "ALL" }
            } else {
                "ALL"
            }
            if (attachment != null) {
                payload["attachmentBase64"] = attachment.base64
                payload["attachmentMimeType"] = attachment.mimeType
                payload["attachmentName"] = attachment.fileName
            }

            db.collection("chat_rooms").document(safeRoomId).collection("messages").document(msgId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessage(roomId: String, messageId: String): Result<Unit> {
        val safeRoomId = if (roomId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) roomId else "general"
        val docPath = "chat_rooms/$safeRoomId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chat_rooms").document(safeRoomId).collection("messages").document(messageId)
                .delete().await()
            logAuditEvent(
                action = "CHAT_MESSAGE_DELETED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Deleted chat message."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        val cleanId = when (val r = InputValidator.validateId(notificationId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "notifications/$cleanId"
        return try {
            requireUserId()
            db.collection("notifications").document(cleanId).delete().await()
            logAuditEvent(
                action = "NOTIFICATION_DELETED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin deleted notification."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendNotification(
        title: String,
        body: String,
        category: NotificationCategory,
        targetUid: String,
        targetDepartmentId: String? = null,
        targetDepartmentName: String? = null,
        targetYear: String? = null,
        targetSection: String? = null,
        targetRoute: String? = null,
        targetEntityId: String? = null,
        courseId: String? = null,
        isUrgent: Boolean = false,
        urgentType: String? = null
    ): Result<Unit> {
        val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Notification title", 2, 100)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanBody = when (val r = InputValidator.validateBoundedText(body, "Notification message", 2, 400)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val safeTarget = if (targetUid == "ALL") {
            "ALL"
        } else {
            when (val r = InputValidator.validateId(targetUid)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
        }
        val safeTargetYear = targetYear?.let { InputValidator.sanitizeText(it).take(40) }
            ?.takeIf { it.isNotBlank() } ?: "ALL"
        val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docPath = "notifications/$notifId"
        return try {
            val uid = requireUserId()
            val senderName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "UniCore Admin")
                .take(60)
                .ifBlank { "UniCore Admin" }
                .let { if (it.length < 2) "Admin" else it }

            val defaultRoute = when (category) {
                NotificationCategory.COURSE -> "COURSES"
                NotificationCategory.QUIZ -> "QUIZZES"
                NotificationCategory.GRADE -> "QUIZZES"
                NotificationCategory.ASSIGNMENT -> "ASSIGNMENTS"
                NotificationCategory.LECTURE -> "LIVE_LECTURES"
                NotificationCategory.CHALLENGE -> "CHALLENGES"
                NotificationCategory.ROLE, NotificationCategory.SECURITY -> "ACCOUNT"
                NotificationCategory.ANNOUNCEMENT -> "CAMPUS_NOTICES"
            }
            val cleanRoute = InputValidator.sanitizeText(targetRoute ?: defaultRoute).take(40)
            val cleanEntityId = targetEntityId?.trim()?.take(128)?.takeIf { it.isNotBlank() }
            val cleanCourseId = courseId?.trim()?.take(128)?.takeIf { it.isNotBlank() }
            val cleanUrgentType = urgentType?.trim()?.uppercase()?.take(40)
                ?.takeIf { it in setOf("TIME_CHANGE", "CANCELLED", "ROOM_CHANGE", "LIVE_STARTED", "CUSTOM") }

            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "body" to cleanBody,
                "category" to category.name,
                "targetUid" to safeTarget,
                "targetYear" to safeTargetYear,
                "senderUid" to uid,
                "senderName" to senderName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanRoute.isNotBlank()) payload["targetRoute"] = cleanRoute
            if (cleanEntityId != null) payload["targetEntityId"] = cleanEntityId
            if (cleanCourseId != null) payload["courseId"] = cleanCourseId
            if (isUrgent) payload["isUrgent"] = true
            if (cleanUrgentType != null) payload["urgentType"] = cleanUrgentType

            if (safeTarget == "ALL") {
                if (!targetDepartmentId.isNullOrBlank()) {
                    payload["targetDepartmentId"] = targetDepartmentId.trim().take(128)
                }
                if (!targetDepartmentName.isNullOrBlank()) {
                    val cleanDept = InputValidator.sanitizeText(targetDepartmentName).take(80)
                    if (cleanDept.isNotBlank()) payload["targetDepartmentName"] = cleanDept
                }
                if (!targetSection.isNullOrBlank()) {
                    val cleanSec = InputValidator.sanitizeText(targetSection).take(40)
                    if (cleanSec.isNotBlank()) {
                        payload["targetSection"] = cleanSec
                        val secKey = ArabicNormalizer.normalizeSectionKey(cleanSec)
                        if (secKey.isNotBlank() && secKey != "ALL") {
                            payload["targetSectionKey"] = secKey
                        }
                    }
                }
            }

            db.collection("notifications").document(notifId).set(payload).await()

            logAuditEvent(
                action = if (isUrgent) "URGENT_ALERT_SENT" else "NOTIFICATION_SENT",
                severity = if (isUrgent) AuditSeverity.WARN else AuditSeverity.INFO,
                targetPath = docPath,
                details = "Sent ${if (isUrgent) "URGENT " else ""}${category.name} notification to $safeTarget ($safeTargetYear)."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSystemSettingsAsSuperAdmin(
        dailyAiLimit: Long,
        dailyWriteLimit: Long,
        aiEnabled: Boolean,
        zeroCostLockActive: Boolean,
        tutorialVideoUrl: String? = null,
        tutorialVideoTitle: String? = null,
        scheduleImportUrl: String? = null,
        pomodoroFocusMinutes: Long = 25L,
        pomodoroBreakMinutes: Long = 5L,
        showAttendanceInProgress: Boolean = true,
        progressAttendanceWeight: Long = 25L,
        footerDevelopedBy: String? = null,
        footerPoweredBy: String? = null,
        footerDirectedBy: String? = null,
        creditsTypewriterEnabled: Boolean = true,
        creditsPlacements: List<String> = listOf("ALL"),
        jitsiDomain: String? = null,
        jitsiFallbackDomain: String? = null
    ): Result<Unit> {
        val cleanJitsiPrimary = when (val r = InputValidator.validateJitsiDomain(jitsiDomain ?: "meet.jit.si", allowEmpty = false)) {
            is InputValidator.ValidationResult.Valid -> r.value ?: "meet.jit.si"
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanJitsiFallback = when (val r = InputValidator.validateJitsiDomain(jitsiFallbackDomain, allowEmpty = true)) {
            is InputValidator.ValidationResult.Valid -> r.value ?: "meet.ffmuc.net"
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanTutorialUrl = when (val r = InputValidator.validateOptionalHttpsUrl(tutorialVideoUrl)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val normalizedScheduleUrl = scheduleImportUrl?.trim()?.takeIf { it.isNotBlank() }?.let {
            com.example.util.XlsxHelper.normalizeScheduleImportUrl(it)
        }
        val cleanScheduleUrl = when (val r = InputValidator.validateOptionalHttpsUrl(normalizedScheduleUrl)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        if (!tutorialVideoTitle.isNullOrBlank() && InputValidator.containsInjectionPayload(tutorialVideoTitle)) {
            return Result.failure(UserValidationException("Tutorial title contains disallowed characters."))
        }
        if (!footerDevelopedBy.isNullOrBlank() && InputValidator.containsInjectionPayload(footerDevelopedBy)) {
            return Result.failure(UserValidationException("Footer text contains disallowed characters."))
        }
        if (!footerPoweredBy.isNullOrBlank() && InputValidator.containsInjectionPayload(footerPoweredBy)) {
            return Result.failure(UserValidationException("Footer text contains disallowed characters."))
        }
        if (!footerDirectedBy.isNullOrBlank() && InputValidator.containsInjectionPayload(footerDirectedBy)) {
            return Result.failure(UserValidationException("Footer text contains disallowed characters."))
        }
        val cleanTutorialTitle = tutorialVideoTitle?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val cleanDevelopedBy = footerDevelopedBy?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val cleanPoweredBy = footerPoweredBy?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val cleanDirectedBy = footerDirectedBy?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val allowedPlacements = setOf("ALL", "NONE", "LOGIN", "HOME", "COURSES", "CHALLENGES", "PROFILE")
        val cleanPlacements = creditsPlacements
            .map { InputValidator.sanitizeText(it).trim().uppercase(Locale.ROOT) }
            .filter { it in allowedPlacements }
            .distinct()
            .ifEmpty { listOf("NONE") }
            .take(8)
        val safeFocusMins = pomodoroFocusMinutes.coerceIn(1L, 180L)
        val safeBreakMins = pomodoroBreakMinutes.coerceIn(1L, 60L)
        val safeAttWeight = progressAttendanceWeight.coerceIn(0L, 60L)

        val docPath = "system_settings/global"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "dailyAiLimitPerUser" to dailyAiLimit.coerceIn(1L, 100L),
                "dailyWriteLimitPerUser" to dailyWriteLimit.coerceIn(10L, 500L),
                "aiEnabled" to aiEnabled,
                "zeroCostLockActive" to zeroCostLockActive,
                "pomodoroFocusMinutes" to safeFocusMins,
                "pomodoroBreakMinutes" to safeBreakMins,
                "showAttendanceInProgress" to showAttendanceInProgress,
                "progressAttendanceWeight" to safeAttWeight,
                "creditsTypewriterEnabled" to creditsTypewriterEnabled,
                "creditsPlacements" to cleanPlacements,
                "jitsiDomain" to cleanJitsiPrimary,
                "jitsiFallbackDomain" to cleanJitsiFallback,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["tutorialVideoUrl"] = cleanTutorialUrl ?: FieldValue.delete()
            updates["tutorialVideoTitle"] = cleanTutorialTitle ?: FieldValue.delete()
            updates["scheduleImportUrl"] = cleanScheduleUrl ?: FieldValue.delete()
            updates["footerDevelopedBy"] = cleanDevelopedBy ?: FieldValue.delete()
            updates["footerPoweredBy"] = cleanPoweredBy ?: FieldValue.delete()
            updates["footerDirectedBy"] = cleanDirectedBy ?: FieldValue.delete()

            db.collection("system_settings").document("global").update(updates).await()

            logAuditEvent(
                action = if (cleanTutorialUrl != null) "TUTORIAL_UPDATED" else "SETTINGS_CHANGED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Super Admin updated settings: aiLimit=$dailyAiLimit, pomodoro=${safeFocusMins}m/${safeBreakMins}m, jitsi=$cleanJitsiPrimary"
            )
            appContext?.let { UniCoreCacheManager.invalidateSystemSettingsSnapshot(it) }
            _settingsRefreshTick.value += 1L
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Bounded Student-App UI & content settings update permitted for both ADMIN and SUPER_ADMIN.
     * Deliberately excludes Super-Admin-only quota caps, AI kill-switch, Zero-Cost lock, and Jitsi domains.
     */
    suspend fun updateStudentAppSettingsAsAdmin(
        tutorialVideoUrl: String? = null,
        tutorialVideoTitle: String? = null,
        scheduleImportUrl: String? = null,
        pomodoroFocusMinutes: Long = 25L,
        pomodoroBreakMinutes: Long = 5L,
        showAttendanceInProgress: Boolean = true,
        progressAttendanceWeight: Long = 25L,
        footerDevelopedBy: String? = null,
        footerPoweredBy: String? = null,
        footerDirectedBy: String? = null,
        creditsTypewriterEnabled: Boolean = true,
        creditsPlacements: List<String> = listOf("ALL")
    ): Result<Unit> {
        val cleanTutorialUrl = when (val r = InputValidator.validateOptionalHttpsUrl(tutorialVideoUrl)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val normalizedScheduleUrl = scheduleImportUrl?.trim()?.takeIf { it.isNotBlank() }?.let {
            com.example.util.XlsxHelper.normalizeScheduleImportUrl(it)
        }
        val cleanScheduleUrl = when (val r = InputValidator.validateOptionalHttpsUrl(normalizedScheduleUrl)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        if (!tutorialVideoTitle.isNullOrBlank() && InputValidator.containsInjectionPayload(tutorialVideoTitle)) {
            return Result.failure(UserValidationException("Tutorial title contains disallowed characters."))
        }
        if (!footerDevelopedBy.isNullOrBlank() && InputValidator.containsInjectionPayload(footerDevelopedBy)) {
            return Result.failure(UserValidationException("Footer text contains disallowed characters."))
        }
        if (!footerPoweredBy.isNullOrBlank() && InputValidator.containsInjectionPayload(footerPoweredBy)) {
            return Result.failure(UserValidationException("Footer text contains disallowed characters."))
        }
        if (!footerDirectedBy.isNullOrBlank() && InputValidator.containsInjectionPayload(footerDirectedBy)) {
            return Result.failure(UserValidationException("Footer text contains disallowed characters."))
        }
        val cleanTutorialTitle = tutorialVideoTitle?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val cleanDevelopedBy = footerDevelopedBy?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val cleanPoweredBy = footerPoweredBy?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val cleanDirectedBy = footerDirectedBy?.let { InputValidator.sanitizeText(it).take(120) }?.takeIf { it.isNotBlank() }
        val allowedPlacements = setOf("ALL", "NONE", "LOGIN", "HOME", "COURSES", "CHALLENGES", "PROFILE")
        val cleanPlacements = creditsPlacements
            .map { InputValidator.sanitizeText(it).trim().uppercase(Locale.ROOT) }
            .filter { it in allowedPlacements }
            .distinct()
            .ifEmpty { listOf("NONE") }
            .take(8)
        val safeFocusMins = pomodoroFocusMinutes.coerceIn(1L, 180L)
        val safeBreakMins = pomodoroBreakMinutes.coerceIn(1L, 60L)
        val safeAttWeight = progressAttendanceWeight.coerceIn(0L, 60L)

        val docPath = "system_settings/global"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "pomodoroFocusMinutes" to safeFocusMins,
                "pomodoroBreakMinutes" to safeBreakMins,
                "showAttendanceInProgress" to showAttendanceInProgress,
                "progressAttendanceWeight" to safeAttWeight,
                "creditsTypewriterEnabled" to creditsTypewriterEnabled,
                "creditsPlacements" to cleanPlacements,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["tutorialVideoUrl"] = cleanTutorialUrl ?: FieldValue.delete()
            updates["tutorialVideoTitle"] = cleanTutorialTitle ?: FieldValue.delete()
            updates["scheduleImportUrl"] = cleanScheduleUrl ?: FieldValue.delete()
            updates["footerDevelopedBy"] = cleanDevelopedBy ?: FieldValue.delete()
            updates["footerPoweredBy"] = cleanPoweredBy ?: FieldValue.delete()
            updates["footerDirectedBy"] = cleanDirectedBy ?: FieldValue.delete()

            db.collection("system_settings").document("global").update(updates).await()

            logAuditEvent(
                action = if (cleanTutorialUrl != null) "TUTORIAL_UPDATED" else "SETTINGS_CHANGED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Admin updated student-app settings: pomodoro=${safeFocusMins}m/${safeBreakMins}m"
            )
            appContext?.let { UniCoreCacheManager.invalidateSystemSettingsSnapshot(it) }
            _settingsRefreshTick.value += 1L
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Student Roster Management & Super Admin Placement Editing ---

    fun observeStudentRoster(): Flow<List<StudentRosterEntry>> = flow {
        val uid = requireUserId()
        val path = "student_roster"
        emitAll(
            db.collection(path)
                .limit(150)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(StudentRosterEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.studentCode }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun upsertRosterEntry(
        rawStudentCode: String,
        rawStudentName: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ): Result<Unit> {
        val code = XlsxHelper.cleanAndValidateStudentCode(rawStudentCode)
            ?: return Result.failure(UserValidationException("كود الطالب غير صالح أو يحتوي على رموز تالفة."))
        val boundedName = when (val r = InputValidator.validateBoundedText(rawStudentName, "Student Name", 2, 80)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanName = XlsxHelper.cleanAndValidateStudentName(boundedName)
            ?: return Result.failure(UserValidationException("أدخل اسم طالب صحيح بدون رموز تالفة أو أحرف غير صالحة."))
        val normName = ArabicNormalizer.normalizeArabicName(cleanName).take(100)
        if (normName.length < 2) {
            return Result.failure(UserValidationException("أدخل اسم الطالب بشكل صحيح."))
        }
        val (cleanDeptName, deptCorrupt) = XlsxHelper.cleanAndValidateRosterMetadataField(departmentName, 80)
        val (cleanYear, yearCorrupt) = XlsxHelper.cleanAndValidateRosterMetadataField(academicYear, 40)
        val (cleanSection, secCorrupt) = XlsxHelper.cleanAndValidateRosterMetadataField(sectionName, 40)
        if (deptCorrupt || yearCorrupt || secCorrupt) {
            return Result.failure(UserValidationException("أحد حقول القسم أو الفرقة أو السكشن يحتوي على رموز غير صالحة."))
        }
        val docPath = "student_roster/$code"
        return try {
            val uid = requireUserId()
            val ref = db.collection("student_roster").document(code)
            val existing = runCatching { ref.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "studentName" to cleanName,
                    "normalizedName" to normName,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updates["departmentId"] = departmentId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
                updates["departmentName"] = cleanDeptName ?: FieldValue.delete()
                updates["academicYear"] = cleanYear ?: FieldValue.delete()
                updates["sectionName"] = cleanSection ?: FieldValue.delete()
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "studentCode" to code,
                    "studentName" to cleanName,
                    "normalizedName" to normName,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
                if (cleanDeptName != null) payload["departmentName"] = cleanDeptName
                if (cleanYear != null) payload["academicYear"] = cleanYear
                if (cleanSection != null) payload["sectionName"] = cleanSection
                ref.set(payload).await()
            }
            logAuditEvent(
                action = "ROSTER_IMPORTED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Saved roster student $code ($cleanName)."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun bulkImportRoster(
        rows: List<ImportedRosterRow>,
        departments: List<AcademicDepartment>
    ): Result<Int> {
        val cleanRows = rows.mapNotNull { row ->
            val validCode = XlsxHelper.cleanAndValidateStudentCode(row.studentCode) ?: return@mapNotNull null
            val validName = XlsxHelper.cleanAndValidateStudentName(row.studentName) ?: return@mapNotNull null
            val (deptClean, deptBad) = XlsxHelper.cleanAndValidateRosterMetadataField(row.departmentName, 80)
            val (yearClean, yearBad) = XlsxHelper.cleanAndValidateRosterMetadataField(row.academicYear, 40)
            val (secClean, secBad) = XlsxHelper.cleanAndValidateRosterMetadataField(row.sectionName, 40)
            if (deptBad || yearBad || secBad) return@mapNotNull null
            row.copy(
                studentCode = validCode,
                studentName = validName,
                normalizedName = ArabicNormalizer.normalizeArabicName(validName).take(100),
                departmentName = deptClean,
                academicYear = yearClean,
                sectionName = secClean
            )
        }
        if (cleanRows.isEmpty()) {
            return Result.failure(
                UserValidationException("الملف فارغ أو لا يحتوي على صفوف صالحة بأعمدة (كود الطالب، اسم الطالب، السكشن).")
            )
        }
        return try {
            val uid = requireUserId()
            var imported = 0
            val chunks = cleanRows.chunked(350)
            for (batchRows in chunks) {
                val batch = db.batch()
                for (row in batchRows) {
                    val ref = db.collection("student_roster").document(row.studentCode)
                    val snap = runCatching { ref.get().await() }.getOrNull()
                    val matchedDept = row.departmentName?.let { dName ->
                        val normD = ArabicNormalizer.normalizeArabicName(dName)
                        departments.firstOrNull { ArabicNormalizer.normalizeArabicName(it.name) == normD }
                    }
                    if (snap != null && snap.exists()) {
                        val updates = mutableMapOf<String, Any>(
                            "studentName" to row.studentName.take(80),
                            "normalizedName" to row.normalizedName.take(100),
                            "updatedBy" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (matchedDept != null) updates["departmentId"] = matchedDept.id
                        if (!row.departmentName.isNullOrBlank()) updates["departmentName"] = row.departmentName.take(80)
                        if (!row.academicYear.isNullOrBlank()) updates["academicYear"] = row.academicYear.take(40)
                        if (!row.sectionName.isNullOrBlank()) updates["sectionName"] = row.sectionName.take(40)
                        batch.update(ref, updates)
                    } else {
                        val payload = mutableMapOf<String, Any>(
                            "studentCode" to row.studentCode,
                            "studentName" to row.studentName.take(80),
                            "normalizedName" to row.normalizedName.take(100),
                            "updatedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (matchedDept != null) payload["departmentId"] = matchedDept.id
                        if (!row.departmentName.isNullOrBlank()) payload["departmentName"] = row.departmentName.take(80)
                        if (!row.academicYear.isNullOrBlank()) payload["academicYear"] = row.academicYear.take(40)
                        if (!row.sectionName.isNullOrBlank()) payload["sectionName"] = row.sectionName.take(40)
                        batch.set(ref, payload)
                    }
                    imported++
                }
                batch.commit().await()
            }
            logAuditEvent(
                action = "ROSTER_IMPORTED",
                severity = AuditSeverity.INFO,
                targetPath = "student_roster",
                details = "Imported/updated $imported student roster records."
            )
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "student_roster")
            Result.failure(e)
        }
    }

    suspend fun unlinkRosterClaim(studentCode: String): Result<Unit> {
        val code = ArabicNormalizer.normalizeStudentCode(studentCode)
        val docPath = "student_roster/$code"
        return try {
            val uid = requireUserId()
            db.collection("student_roster").document(code).update(
                mapOf(
                    "claimedByUid" to FieldValue.delete(),
                    "claimedAtMillis" to FieldValue.delete(),
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRosterEntry(studentCode: String): Result<Unit> {
        val code = ArabicNormalizer.normalizeStudentCode(studentCode)
        val docPath = "student_roster/$code"
        return try {
            requireUserId()
            db.collection("student_roster").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllRosterEntries(): Result<Int> {
        val path = "student_roster"
        return try {
            requireUserId()
            var totalDeleted = 0
            var batches = 0
            while (batches < 30) {
                val snap = db.collection(path).limit(350).get().await()
                FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
                if (snap.isEmpty) break
                val batch = db.batch()
                snap.documents.forEach { doc ->
                    batch.delete(doc.reference)
                }
                batch.commit().await()
                totalDeleted += snap.size()
                batches++
                if (snap.size() < 350) break
            }
            if (totalDeleted > 0) {
                logAuditEvent(
                    action = "ROSTER_CLEARED",
                    severity = AuditSeverity.WARN,
                    targetPath = path,
                    details = "Deleted all $totalDeleted student roster records."
                )
            }
            Result.success(totalDeleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudentPlacementAsSuperAdmin(
        targetUser: UserProfile,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String,
        studentCode: String?
    ): Result<Unit> {
        val cleanUid = when (val r = InputValidator.validateId(targetUser.userId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanDept = when (val r = InputValidator.validateBoundedText(departmentName, "Department", 2, 80)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanYear = when (val r = InputValidator.validateBoundedText(academicYear, "Academic Year", 1, 40)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanSec = when (val r = InputValidator.validateBoundedText(sectionName, "Section", 1, 40)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanCode = studentCode?.trim()?.takeIf { it.isNotBlank() }?.let {
            ArabicNormalizer.normalizeStudentCode(it).takeIf { c -> c.length in 2..40 }
                ?: return Result.failure(UserValidationException("كود الطالب غير صالح."))
        }
        val docPath = "users/$cleanUid"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "departmentName" to cleanDept,
                "academicYear" to cleanYear,
                "sectionName" to cleanSec,
                "sectionKey" to ArabicNormalizer.normalizeSectionKey(cleanSec),
                "placementCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["departmentId"] = departmentId?.takeIf { it.isNotBlank() } ?: ""
            updates["studentCode"] = cleanCode ?: FieldValue.delete()

            db.collection("users").document(cleanUid).update(updates).await()

            logAuditEvent(
                action = "USER_PLACEMENT_UPDATED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Super Admin updated placement for ${targetUser.displayName}: $cleanDept / $cleanYear / $cleanSec (code=${cleanCode ?: "-"})."
            )
            sendNotification(
                title = "تحديث البيانات الأكاديمية",
                body = "تم تحديث بياناتك الدراسية بواسطة السوبر أدمن: $cleanDept — $cleanYear — $cleanSec",
                category = NotificationCategory.ROLE,
                targetUid = cleanUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchUserEmailForReport(uid: String): String? {
        if (uid.isBlank()) return null
        return runCatching {
            db.collection("users").document(uid).collection("private").document("pii").get().await()
                .getString("email")
                ?.takeIf { it.contains("@") && !it.endsWith("@unicore.edu") }
        }.getOrNull()
    }

    suspend fun logAuditEvent(
        action: String,
        severity: AuditSeverity,
        targetPath: String,
        details: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docPath = "audit_logs/$logId"
        val actorLabel = InputValidator.sanitizeText(
            auth.currentUser?.displayName ?: auth.currentUser?.email ?: uid
        ).take(80).ifBlank { uid }.let { if (it.length < 2) "user" else it }

        try {
            db.collection("audit_logs").document(logId).set(
                mapOf(
                    "actorUid" to uid,
                    "actorLabel" to actorLabel,
                    "action" to action,
                    "severity" to severity.name,
                    "targetPath" to targetPath.take(180).ifBlank { "unknown" },
                    "details" to InputValidator.sanitizeText(details).take(400).ifBlank { "Security event" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
        }
    }

    private fun unwrapAndLog(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
