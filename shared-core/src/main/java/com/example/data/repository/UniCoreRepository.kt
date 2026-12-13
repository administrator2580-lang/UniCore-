package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.unicore.core.CoreRuntimeConfig
import com.unicore.core.rbac.UniCoreRbac
import com.example.data.OperationType
import com.example.data.cache.UniCoreCacheManager
import com.example.data.handleFirestoreError
import com.example.data.model.AcademicDepartment
import com.example.data.model.AssignmentItem
import com.example.data.model.AssignmentSubmission
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AuditSeverity
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.InstructionNotice
import com.example.data.model.InstructionPriority
import com.example.data.model.LeaderboardEntry
import com.example.data.model.Lecture
import com.example.data.model.LectureAttendance
import com.example.data.model.LectureStatus
import com.example.data.model.MaterialType
import com.example.data.model.NotificationCategory
import com.example.data.model.Quiz
import com.example.data.model.QuizAnswerKey
import com.example.data.model.QuizAttempt
import com.example.data.model.RoleInvite
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.RenewableEnergyTimetablePreset
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleItemType
import com.example.data.model.ScheduleTimetable
import com.example.data.model.SectionMessage
import com.example.data.model.SectionMessageType
import com.example.data.model.StudentRosterEntry
import com.example.data.model.StudyChatMessage
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VerifiedFileRecord
import com.example.data.model.archiveMonthPair
import com.example.security.FirestoreQuotaTracker
import com.example.security.ImageAttachmentHelper
import com.example.security.InputValidator
import com.example.security.ProfanityFilter
import com.example.security.SecureFileValidator
import com.example.security.UserValidationException
import com.example.security.ZeroCostQuotaManager
import com.example.util.ArabicNormalizer
import com.example.util.ImportedScheduleRow
import com.example.util.XlsxHelper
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
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class UniCoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(CoreRuntimeConfig.firestoreDatabaseId)
    )

    companion object {
        const val BOOTSTRAPPED_SUPER_ADMIN_EMAIL = "fvathyvhmed@gmail.com"
        const val MAX_INLINE_COURSE_FILE_BYTES = 2_097_152L // 2 MB Spark-plan chunk limit
        private const val CHUNK_RAW_BYTES = 512 * 1024 // 512 KB raw -> ~683 KB Base64 (< 750 KB rule)
        private const val FAST_SESSION_PREFS = "unicore_fast_session"
        private const val HEARTBEAT_COOLDOWN_MS = 30 * 60 * 1000L // 30 minutes

        fun getCachedUserRole(context: Context, uid: String): UserRole? {
            if (uid.isBlank()) return null
            val raw = context.applicationContext
                .getSharedPreferences(FAST_SESSION_PREFS, Context.MODE_PRIVATE)
                .getString("role_$uid", null)
                ?: return null
            return UniCoreRbac.parseRole(raw)
        }
    }

    private val lastHeartbeatWriteMs = ConcurrentHashMap<String, Long>()
    private data class TtlEntry<T>(val savedAtMs: Long, val value: T)
    private val homeSummaryTtlCache = ConcurrentHashMap<String, TtlEntry<Any>>()

    fun clearHomeSummaryCache() {
        homeSummaryTtlCache.clear()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> getCachedTtlList(key: String, ttlMs: Long = 5 * 60 * 1000L): List<T>? {
        val entry = homeSummaryTtlCache[key] ?: return null
        if (System.currentTimeMillis() - entry.savedAtMs > ttlMs) {
            homeSummaryTtlCache.remove(key)
            return null
        }
        FirestoreQuotaTracker.recordCacheHit(1L)
        return entry.value as? List<T>
    }

    private fun <T : Any> putCachedTtlList(key: String, list: List<T>) {
        homeSummaryTtlCache[key] = TtlEntry(System.currentTimeMillis(), list)
    }

    suspend fun findStudentProfileByCode(normCode: String): UserProfile? {
        if (normCode.isBlank()) return null
        return try {
            val snap = db.collection("users")
                .whereEqualTo("studentCode", normCode)
                .limit(1)
                .get()
                .await()
            FirestoreQuotaTracker.recordRead("users", snap.size().toLong(), snap.metadata.isFromCache)
            snap.documents.firstOrNull()?.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun countBillableChanges(snap: QuerySnapshot): Int =
        snap.documentChanges.count {
            it.type == DocumentChange.Type.ADDED || it.type == DocumentChange.Type.MODIFIED
        }

    suspend fun probeServerClockOffset(): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://www.googleapis.com/generate_204").openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                useCaches = false
            }
            try {
                conn.connect()
                val dateHeader = conn.getHeaderField("Date")
                if (!dateHeader.isNullOrBlank()) {
                    val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
                    val serverMs = fmt.parse(dateHeader)?.time
                    if (serverMs != null && serverMs > 0L) {
                        val offset = serverMs - System.currentTimeMillis()
                        FirestoreQuotaTracker.updateServerClockOffset(offset)
                        return@withContext Result.success(offset)
                    }
                }
            } finally {
                conn.disconnect()
            }
            Result.success(FirestoreQuotaTracker.snapshot.value.serverClockOffsetMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    /**
     * Ensures user profile, private PII, and any pending email-based role invite are synced
     * cleanly using parallelized Firestore lookups and local fast-session caching.
     */
    suspend fun ensureUserSessionProfile(
        governance: UniCoreGovernanceRepository,
        context: Context? = null
    ): Result<UserRole> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        val prefs = context?.applicationContext?.getSharedPreferences(FAST_SESSION_PREFS, Context.MODE_PRIVATE)
        return try {
            val today = ZeroCostQuotaManager.currentUtcDayKey()
            val normalizedEmail = user.email?.trim()?.lowercase(Locale.ROOT)
            val isBootstrappedSuperAdmin =
                normalizedEmail == BOOTSTRAPPED_SUPER_ADMIN_EMAIL && user.isEmailVerified

            val snapshot = coroutineScope {
                val superDeferred = async {
                    if (isBootstrappedSuperAdmin) true
                    else runCatching {
                        db.collection("super_admins").document(uid).get().await().exists()
                    }.getOrDefault(false)
                }
                val adminDeferred = async {
                    runCatching {
                        db.collection("admins").document(uid).get().await().exists()
                    }.getOrDefault(false)
                }
                val doctorDeferred = async {
                    runCatching {
                        db.collection("doctors").document(uid).get().await().exists()
                    }.getOrDefault(false)
                }
                val userSnapDeferred = async {
                    runCatching {
                        db.collection("users").document(uid).get().await()
                    }.getOrNull()
                }
                BootstrapSnapshot(
                    pendingInvite = null,
                    hasSuperAdminDoc = superDeferred.await(),
                    hasAdminDoc = adminDeferred.await(),
                    hasDoctorDoc = doctorDeferred.await(),
                    userSnap = userSnapDeferred.await()
                )
            }
            val hasSuperAdminDoc = snapshot.hasSuperAdminDoc
            val hasAdminDoc = snapshot.hasAdminDoc
            val hasDoctorDoc = snapshot.hasDoctorDoc
            val userSnap = snapshot.userSnap
            if (userSnap != null) {
                FirestoreQuotaTracker.recordRead("users", 1L, userSnap.metadata.isFromCache)
            }

            val existingDocRole = UserRole.fromRaw(userSnap?.getString("role"))
            val resolvedRole = when {
                isBootstrappedSuperAdmin || hasSuperAdminDoc || existingDocRole == UserRole.SUPER_ADMIN -> UserRole.SUPER_ADMIN
                hasAdminDoc || existingDocRole == UserRole.ADMIN -> UserRole.ADMIN
                hasDoctorDoc || existingDocRole == UserRole.DOCTOR -> UserRole.DOCTOR
                else -> UserRole.STUDENT
            }

            if (isBootstrappedSuperAdmin && prefs?.getBoolean("super_bootstrapped_$uid", false) != true) {
                runCatching {
                    val superRef = db.collection("super_admins").document(uid)
                    if (!superRef.get().await().exists()) {
                        superRef.set(
                            mapOf(
                                "userId" to uid,
                                "email" to (normalizedEmail ?: BOOTSTRAPPED_SUPER_ADMIN_EMAIL),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        FirestoreQuotaTracker.recordWrite(1L)
                    }
                    val settingsRef = db.collection("system_settings").document("global")
                    if (!settingsRef.get().await().exists()) {
                        settingsRef.set(
                            mapOf(
                                "dailyAiLimitPerUser" to 20L,
                                "dailyWriteLimitPerUser" to 100L,
                                "maxFileUploadBytes" to 5_242_880L,
                                "aiEnabled" to true,
                                "zeroCostLockActive" to false,
                                "updatedBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        FirestoreQuotaTracker.recordWrite(1L)
                    }
                    prefs?.edit()?.putBoolean("super_bootstrapped_$uid", true)?.apply()
                }
            }

            // Create /users/{uid} as STUDENT (or SUPER_ADMIN if bootstrapped Super Admin)
            val userRef = db.collection("users").document(uid)
            val cleanName = InputValidator.sanitizeText(user.displayName ?: "UniCore Learner")
                .take(60)
                .ifBlank { "UniCore Learner" }
                .let { if (it.length < 2) "Learner" else it }

            val nowMs = System.currentTimeMillis()
            if (userSnap != null && !userSnap.exists()) {
                val initialRole = if (isBootstrappedSuperAdmin) UserRole.SUPER_ADMIN.name else UserRole.STUDENT.name
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "role" to initialRole,
                    "aiCallsToday" to 0L,
                    "writesToday" to 0L,
                    "quotaDayKey" to today,
                    "lastActiveAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(createPayload).await()
                FirestoreQuotaTracker.recordWrite(1L)
                lastHeartbeatWriteMs[uid] = nowMs
                prefs?.edit()?.putLong("last_active_sync_$uid", nowMs)?.apply()
            } else if (userSnap != null && userSnap.exists()) {
                val existingDay = userSnap.getString("quotaDayKey") ?: ""
                val needsQuotaReset = existingDay != today
                val needsRolePromo = isBootstrappedSuperAdmin && existingDocRole != UserRole.SUPER_ADMIN
                val lastSyncedMs = maxOf(
                    lastHeartbeatWriteMs[uid] ?: 0L,
                    prefs?.getLong("last_active_sync_$uid", 0L) ?: 0L
                )
                val heartbeatDue = (nowMs - lastSyncedMs) >= HEARTBEAT_COOLDOWN_MS ||
                    !userSnap.contains("lastActiveAtMillis")
                if (needsQuotaReset || needsRolePromo || heartbeatDue) {
                    val updates = mutableMapOf<String, Any>(
                        "lastActiveAtMillis" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (needsQuotaReset) {
                        updates["aiCallsToday"] = 0L
                        updates["writesToday"] = 0L
                        updates["quotaDayKey"] = today
                    }
                    if (needsRolePromo) {
                        updates["role"] = UserRole.SUPER_ADMIN.name
                    }
                    runCatching {
                        userRef.update(updates).await()
                        FirestoreQuotaTracker.recordWrite(1L)
                        lastHeartbeatWriteMs[uid] = nowMs
                        prefs?.edit()?.putLong("last_active_sync_$uid", nowMs)?.apply()
                    }
                } else {
                    FirestoreQuotaTracker.recordSkippedHeartbeat()
                }
            }

            // Store PII isolated in /users/{uid}/private/pii (skip lookup if already cached locally)
            if (prefs?.getBoolean("pii_saved_$uid", false) != true) {
                runCatching {
                    val piiRef = userRef.collection("private").document("pii")
                    val email = (normalizedEmail ?: "unknown@unicore.edu").take(120)
                    if (!piiRef.get().await().exists()) {
                        piiRef.set(
                            mapOf(
                                "userId" to uid,
                                "email" to email,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    prefs?.edit()?.putBoolean("pii_saved_$uid", true)?.apply()
                }
            }

            val effectiveRole = resolvedRole

            prefs?.edit()?.putString("role_$uid", effectiveRole.name)?.apply()

            if (prefs?.getString("last_audit_day_$uid", null) != today) {
                runCatching {
                    governance.logAuditEvent(
                        action = "AUTH_SUCCESS",
                        severity = AuditSeverity.INFO,
                        targetPath = "users/$uid",
                        details = "Authenticated session initialized with role ${effectiveRole.name}."
                    )
                    prefs?.edit()?.putString("last_audit_day_$uid", today)?.apply()
                }
            }

            Result.success(effectiveRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallbackRole = prefs?.let { getCachedUserRole(context, uid) }
            if (fallbackRole != null) {
                Result.success(fallbackRole)
            } else {
                handleFirestoreError(e, OperationType.WRITE, "users/$uid")
                Result.failure(e)
            }
        }
    }

    private data class BootstrapSnapshot(
        val pendingInvite: RoleInvite?,
        val hasSuperAdminDoc: Boolean,
        val hasAdminDoc: Boolean,
        val hasDoctorDoc: Boolean,
        val userSnap: DocumentSnapshot?
    )

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordRead("users", if (snap.exists()) 1L else 0L, snap.metadata.isFromCache)
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    private fun sanitizeYearOrAll(rawYear: String?): String =
        rawYear?.let { InputValidator.sanitizeText(it).take(40) }
            ?.takeIf { it.isNotBlank() }
            ?: "ALL"

    fun observeCourses(isAdmin: Boolean, studentYear: String = ""): Flow<List<Course>> = flow {
        val uid = requireUserId()
        val path = "courses"
        val cleanYear = studentYear.trim()
        val query = when {
            isAdmin -> db.collection(path).limit(150)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(150)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(150)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(Course::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeQuizzes(isAdmin: Boolean, studentYear: String = ""): Flow<List<Quiz>> = flow {
        val uid = requireUserId()
        val path = "quizzes"
        val cleanYear = studentYear.trim()
        val cacheKey = "quizzes_${uid}_${isAdmin}_$cleanYear"
        val query = when {
            isAdmin -> db.collection(path).limit(100)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(100)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    val list = snap.toObjects(Quiz::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    putCachedTtlList(cacheKey, list)
                    list
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun fetchQuizzesCached(isAdmin: Boolean, studentYear: String = ""): Flow<List<Quiz>> = flow {
        val uid = requireUserId()
        val path = "quizzes"
        val cleanYear = studentYear.trim()
        val cacheKey = "quizzes_${uid}_${isAdmin}_$cleanYear"
        getCachedTtlList<Quiz>(cacheKey)?.let { cached ->
            emit(cached)
            return@flow
        }
        val query = when {
            isAdmin -> db.collection(path).limit(100)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(100)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(100)
        }
        try {
            val snap = query.get().await()
            FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
            val list = snap.toObjects(Quiz::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            putCachedTtlList(cacheKey, list)
            emit(list)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            unwrapAndLog(error, OperationType.LIST, path, uid)
            throw error
        }
    }

    fun observeQuizAttempts(isAdmin: Boolean): Flow<List<QuizAttempt>> = flow {
        val uid = requireUserId()
        val path = "quiz_attempts"
        val cacheKey = "quiz_attempts_${uid}_$isAdmin"
        val query = if (isAdmin) {
            db.collection(path).limit(120)
        } else {
            db.collection(path).whereEqualTo("userId", uid).limit(120)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    val list = snap.toObjects(QuizAttempt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: Long.MAX_VALUE }
                    putCachedTtlList(cacheKey, list)
                    list
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun fetchQuizAttemptsCached(isAdmin: Boolean): Flow<List<QuizAttempt>> = flow {
        val uid = requireUserId()
        val path = "quiz_attempts"
        val cacheKey = "quiz_attempts_${uid}_$isAdmin"
        getCachedTtlList<QuizAttempt>(cacheKey)?.let { cached ->
            emit(cached)
            return@flow
        }
        val query = if (isAdmin) {
            db.collection(path).limit(120)
        } else {
            db.collection(path).whereEqualTo("userId", uid).limit(120)
        }
        try {
            val snap = query.get().await()
            FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
            val list = snap.toObjects(QuizAttempt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.updatedAt?.seconds ?: Long.MAX_VALUE }
            putCachedTtlList(cacheKey, list)
            emit(list)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            unwrapAndLog(error, OperationType.LIST, path, uid)
            throw error
        }
    }

    fun observeVerifiedFiles(userId: String): Flow<List<VerifiedFileRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user file observation." }
        val path = "users/$userId/files"
        emitAll(
            db.collection("users").document(userId).collection("files")
                .limit(100)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot("user_files", snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(VerifiedFileRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createCourse(
        title: String,
        description: String,
        materialLink: String?,
        materialType: MaterialType,
        published: Boolean,
        governance: UniCoreGovernanceRepository,
        attachedFile: SecureFileValidator.ValidatedFile? = null,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null,
        videoUrl: String? = null,
        videoTitle: String? = null
    ): Result<Unit> {
        var docPath = "courses"
        val docRef = db.collection("courses").document()
        var createdDoc = false
        return try {
            val uid = requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Course title", 3, 100)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanDesc = when (val r = InputValidator.validateBoundedText(description, "Description", 1, 600)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanLink = when (val r = InputValidator.validateOptionalHttpsUrl(materialLink)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanVideoUrl = when (val r = InputValidator.validateOptionalHttpsUrl(videoUrl)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }

            val encodedChunks = if (attachedFile != null) {
                if (attachedFile.sizeBytes > MAX_INLINE_COURSE_FILE_BYTES) {
                    return Result.failure(
                        UserValidationException(
                            "Direct file uploads are limited to 2 MB. For larger files, connect a Google Drive folder instead."
                        )
                    )
                }
                withContext(Dispatchers.IO) {
                    val fileBytes = File(attachedFile.sandboxPath).readBytes()
                    if (fileBytes.isEmpty()) throw IllegalStateException("Selected attachment is empty.")
                    val chunks = mutableListOf<String>()
                    var offset = 0
                    while (offset < fileBytes.size) {
                        val end = (offset + CHUNK_RAW_BYTES).coerceAtMost(fileBytes.size)
                        val slice = fileBytes.copyOfRange(offset, end)
                        chunks.add(Base64.encodeToString(slice, Base64.NO_WRAP))
                        offset = end
                    }
                    chunks
                }
            } else {
                emptyList()
            }

            if (encodedChunks.size > 6) {
                return Result.failure(UserValidationException("Attached file exceeds maximum chunk count."))
            }

            val instructorName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Instructor")
                .take(60)
                .ifBlank { "Instructor" }
                .let { if (it.length < 2) "Instructor" else it }

            val resolvedType = if (attachedFile != null) MaterialType.FILE else materialType
            docPath = docRef.path

            val safeYear = sanitizeYearOrAll(academicYear)
            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "instructorId" to uid,
                "instructorName" to instructorName,
                "materialType" to resolvedType.name,
                "academicYear" to safeYear,
                "hasAttachment" to (attachedFile != null),
                "published" to if (attachedFile != null) false else published,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanLink != null) payload["materialLink"] = cleanLink
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank() && departmentName.length >= 2) {
                payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            }
            if (!sectionName.isNullOrBlank()) {
                payload["sectionName"] = InputValidator.sanitizeText(sectionName).take(40)
            }
            if (cleanVideoUrl != null) {
                payload["videoUrl"] = cleanVideoUrl
                val cleanVideoTitle = InputValidator.sanitizeText(videoTitle ?: "").take(120)
                if (cleanVideoTitle.isNotBlank()) payload["videoTitle"] = cleanVideoTitle
            }
            if (attachedFile != null) {
                payload["attachmentName"] = attachedFile.originalName.take(140)
                payload["attachmentMimeType"] = attachedFile.mimeType
                payload["attachmentSizeBytes"] = attachedFile.sizeBytes
                payload["chunkCount"] = encodedChunks.size.toLong()
                payload["attachmentSha256"] = attachedFile.sha256Hex
            }

            docRef.set(payload).await()
            createdDoc = true

            if (attachedFile != null) {
                encodedChunks.forEachIndexed { index, base64Data ->
                    docRef.collection("chunks").document(index.toString()).set(
                        mapOf(
                            "chunkIndex" to index.toLong(),
                            "data" to base64Data,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                if (published) {
                    docRef.update(
                        mapOf(
                            "published" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            incrementDailyCounter(uid, isAi = false)
            if (published) {
                governance.sendNotification(
                    title = cleanTitle,
                    body = if (attachedFile != null) {
                        "$instructorName uploaded ${attachedFile.originalName}."
                    } else {
                        "$instructorName published new course material."
                    },
                    category = NotificationCategory.COURSE,
                    targetUid = "ALL",
                    targetDepartmentId = departmentId,
                    targetDepartmentName = departmentName,
                    targetYear = safeYear,
                    targetSection = sectionName
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (createdDoc && attachedFile != null) {
                runCatching { deleteCourse(docRef.id) }
            }
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCourseDetails(
        courseId: String,
        title: String,
        description: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String? = null,
        videoUrl: String? = null,
        videoTitle: String? = null
    ): Result<Unit> {
        val docPath = "courses/$courseId"
        return try {
            requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Course title", 3, 100)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanDesc = when (val r = InputValidator.validateBoundedText(description, "Description", 1, 600)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanVideoUrl = when (val r = InputValidator.validateOptionalHttpsUrl(videoUrl)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["departmentId"] = departmentId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
            updates["departmentName"] = if (!departmentName.isNullOrBlank() && departmentName.length >= 2) {
                InputValidator.sanitizeText(departmentName).take(80)
            } else {
                FieldValue.delete()
            }
            updates["academicYear"] = sanitizeYearOrAll(academicYear)
            updates["sectionName"] = if (!sectionName.isNullOrBlank()) {
                InputValidator.sanitizeText(sectionName).take(40)
            } else {
                FieldValue.delete()
            }
            if (cleanVideoUrl != null) {
                updates["videoUrl"] = cleanVideoUrl
                val cleanVideoTitle = InputValidator.sanitizeText(videoTitle ?: "").take(120)
                updates["videoTitle"] = if (cleanVideoTitle.isNotBlank()) cleanVideoTitle else FieldValue.delete()
            } else {
                updates["videoUrl"] = FieldValue.delete()
                updates["videoTitle"] = FieldValue.delete()
            }
            db.collection("courses").document(courseId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun downloadOrOpenCourseAttachment(context: Context, course: Course): Result<File> {
        val docPath = "courses/${course.id}/chunks"
        return try {
            requireUserId()
            if (!course.hasAttachment || course.chunkCount <= 0L || course.attachmentSha256.isNullOrBlank()) {
                return Result.failure(IllegalStateException("This course does not have a downloadable attachment."))
            }
            val safeName = (course.attachmentName ?: "material.pdf")
                .replace(Regex("[^a-zA-Z0-9._\\-\\u0600-\\u06FF ]"), "_")
                .take(80)
                .ifBlank { "material.pdf" }
            val cacheDir = UniCoreCacheManager.courseCacheDir(context)
            val targetFile = File(cacheDir, "course_${course.id}_$safeName")
            if (!targetFile.canonicalPath.startsWith(cacheDir.canonicalPath + File.separator)) {
                return Result.failure(SecurityException("Invalid local cache path."))
            }

            withContext(Dispatchers.IO) {
                UniCoreCacheManager.evictSupersededCourseFiles(context, course.id, keepFileName = targetFile.name)
            }

            if (targetFile.exists() && targetFile.length() > 0L) {
                val existingSha = withContext(Dispatchers.IO) {
                    sha256Hex(targetFile.readBytes())
                }
                if (existingSha.equals(course.attachmentSha256, ignoreCase = true)) {
                    runCatching { targetFile.setLastModified(System.currentTimeMillis()) }
                    FirestoreQuotaTracker.recordCacheHit(1L)
                    return Result.success(targetFile)
                }
                targetFile.delete()
            }

            val chunkSnapshots = db.collection("courses")
                .document(course.id)
                .collection("chunks")
                .get()
                .await()
            FirestoreQuotaTracker.recordRead(
                "courses_chunks",
                chunkSnapshots.size().toLong(),
                chunkSnapshots.metadata.isFromCache
            )

            val orderedChunks = chunkSnapshots.documents
                .mapNotNull { doc ->
                    val idx = doc.getLong("chunkIndex") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                    val data = doc.getString("data") ?: return@mapNotNull null
                    idx to data
                }
                .sortedBy { it.first }

            if (orderedChunks.size.toLong() < course.chunkCount) {
                return Result.failure(IllegalStateException("Attachment chunks are incomplete."))
            }

            val assembledBytes = withContext(Dispatchers.IO) {
                val out = ByteArrayOutputStream()
                orderedChunks.forEach { (_, b64) ->
                    out.write(Base64.decode(b64, Base64.DEFAULT))
                }
                out.toByteArray()
            }

            val actualSha = sha256Hex(assembledBytes)
            if (!actualSha.equals(course.attachmentSha256, ignoreCase = true)) {
                return Result.failure(SecurityException("File integrity check (SHA-256) failed."))
            }

            withContext(Dispatchers.IO) {
                val tmp = File(cacheDir, "course_${course.id}_$safeName.tmp")
                tmp.writeBytes(assembledBytes)
                if (targetFile.exists()) targetFile.delete()
                tmp.renameTo(targetFile)
                UniCoreCacheManager.evictSupersededCourseFiles(context, course.id, keepFileName = targetFile.name)
            }
            Result.success(targetFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, docPath)
            Result.failure(e)
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    suspend fun deleteCourse(courseId: String): Result<Unit> {
        val docPath = "courses/$courseId"
        return try {
            requireUserId()
            runCatching {
                val chunks = db.collection("courses").document(courseId).collection("chunks").get().await()
                chunks.documents.forEach { it.reference.delete().await() }
            }
            db.collection("courses").document(courseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createQuizWithAnswerKey(
        courseId: String,
        title: String,
        durationMinutes: Int,
        startAtMillis: Long = 0L,
        endAtMillis: Long = 0L,
        quizImage: ImageAttachmentHelper.CompressedImage? = null,
        questionPrompts: List<String>,
        optionBlocks: List<String>,
        correctOptionIndices: List<Int>,
        governance: UniCoreGovernanceRepository,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ): Result<Unit> {
        var docPath = "quizzes"
        val quizRef = db.collection("quizzes").document()
        var createdDoc = false
        return try {
            val uid = requireUserId()
            if (courseId.isBlank()) return Result.failure(UserValidationException("Select a course first."))
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Quiz title", 3, 100)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanPrompts = questionPrompts.mapNotNull { raw ->
                when (val r = InputValidator.validateBoundedText(raw, "Question", 3, 250)) {
                    is InputValidator.ValidationResult.Valid -> r.value
                    is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
                }
            }
            if (cleanPrompts.isEmpty() || cleanPrompts.size != optionBlocks.size || cleanPrompts.size != correctOptionIndices.size) {
                return Result.failure(UserValidationException("Provide at least 1 complete question."))
            }

            val cleanOptionBlocks = optionBlocks.map { block ->
                ProfanityFilter.assertCleanText(block)
                val opts = block.split("|").map { InputValidator.sanitizeText(it).take(80) }.filter { it.isNotBlank() }
                if (opts.size < 2) return Result.failure(UserValidationException("Each question needs at least 2 options."))
                if (opts.size > 6) return Result.failure(UserValidationException("Maximum 6 options per question."))
                opts.joinToString("|")
            }

            val safeStartMs = startAtMillis.coerceAtLeast(0L)
            val safeEndMs = endAtMillis.coerceAtLeast(0L)
            if (safeStartMs > 0L && safeEndMs > 0L && safeEndMs <= safeStartMs) {
                return Result.failure(UserValidationException("Quiz closing time must be after opening time."))
            }

            val imageChunks = if (quizImage != null) {
                val chunkLen = 450_000
                val list = mutableListOf<String>()
                var pos = 0
                while (pos < quizImage.base64.length) {
                    val end = (pos + chunkLen).coerceAtMost(quizImage.base64.length)
                    list.add(quizImage.base64.substring(pos, end))
                    pos = end
                }
                if (list.size > 4) {
                    return Result.failure(UserValidationException("Quiz image exceeds maximum allowed size."))
                }
                list
            } else {
                emptyList()
            }

            val safeCorrect = correctOptionIndices.mapIndexed { i, idx ->
                val count = cleanOptionBlocks[i].split("|").size
                idx.coerceIn(0, (count - 1).coerceAtLeast(0)).toLong()
            }

            val parentCourseSnap = runCatching {
                db.collection("courses").document(courseId).get().await()
            }.getOrNull()
            val resolvedDeptId = departmentId?.takeIf { it.isNotBlank() } ?: parentCourseSnap?.getString("departmentId")
            val resolvedDeptName = departmentName?.takeIf { it.isNotBlank() } ?: parentCourseSnap?.getString("departmentName")
            val resolvedYear = sanitizeYearOrAll(
                academicYear?.takeIf { it.isNotBlank() } ?: parentCourseSnap?.getString("academicYear")
            )
            val resolvedSection = sectionName?.takeIf { it.isNotBlank() } ?: parentCourseSnap?.getString("sectionName")

            val (archiveMonthKey, archiveMonthLabel) = archiveMonthPair(System.currentTimeMillis(), isArabic = false)
            val resolvedCourseTitle = parentCourseSnap?.getString("title")
                ?.let { InputValidator.sanitizeText(it).take(100) }
                ?.takeIf { it.isNotBlank() }

            docPath = quizRef.path
            val mins = durationMinutes.coerceIn(1, 180).toLong()
            val payload = mutableMapOf<String, Any>(
                "courseId" to courseId,
                "academicYear" to resolvedYear,
                "archiveMonthKey" to archiveMonthKey,
                "archiveMonthLabel" to archiveMonthLabel,
                "title" to cleanTitle,
                "durationMinutes" to mins,
                "questionPrompts" to cleanPrompts,
                "optionBlocks" to cleanOptionBlocks,
                "hasImage" to (quizImage != null),
                "published" to (quizImage == null),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resolvedCourseTitle != null) payload["courseTitle"] = resolvedCourseTitle
            if (!resolvedDeptId.isNullOrBlank()) payload["departmentId"] = resolvedDeptId
            if (!resolvedDeptName.isNullOrBlank()) {
                val cleanDept = InputValidator.sanitizeText(resolvedDeptName).take(80)
                if (cleanDept.isNotBlank()) payload["departmentName"] = cleanDept
            }
            if (!resolvedSection.isNullOrBlank()) {
                val cleanSec = InputValidator.sanitizeText(resolvedSection).take(40)
                if (cleanSec.isNotBlank()) payload["sectionName"] = cleanSec
            }
            if (safeStartMs > 0L) payload["startAtMillis"] = safeStartMs
            if (safeEndMs > 0L) payload["endAtMillis"] = safeEndMs
            if (quizImage != null) {
                payload["imageName"] = quizImage.fileName
                payload["imageMimeType"] = quizImage.mimeType
                payload["chunkCount"] = imageChunks.size.toLong()
            }

            quizRef.set(payload).await()
            createdDoc = true

            if (quizImage != null) {
                imageChunks.forEachIndexed { idx, chunkData ->
                    quizRef.collection("assets").document(idx.toString()).set(
                        mapOf(
                            "chunkIndex" to idx.toLong(),
                            "data" to chunkData,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                quizRef.update(
                    mapOf(
                        "published" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val keyRef = quizRef.collection("private").document("answer_key")
            docPath = keyRef.path
            keyRef.set(
                mapOf(
                    "quizId" to quizRef.id,
                    "correctIndices" to safeCorrect,
                    "passingScore" to 70L,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            incrementDailyCounter(uid, isAi = false)
            governance.sendNotification(
                title = cleanTitle,
                body = "New ${cleanPrompts.size}-question quiz published ($mins min).",
                category = NotificationCategory.QUIZ,
                targetUid = "ALL",
                targetDepartmentId = resolvedDeptId,
                targetDepartmentName = resolvedDeptName,
                targetYear = resolvedYear,
                targetSection = resolvedSection,
                targetRoute = "QUIZZES",
                targetEntityId = quizRef.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (createdDoc) {
                runCatching { deleteQuiz(quizRef.id) }
            }
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadQuizImageBytes(quiz: Quiz, context: Context? = null): Result<ByteArray?> {
        if (!quiz.hasImage || quiz.chunkCount <= 0L) return Result.success(null)
        val docPath = "quizzes/${quiz.id}/assets"
        val versionTag = "${quiz.updatedAt?.seconds ?: 0L}_${quiz.updatedAt?.nanoseconds ?: 0}_${quiz.chunkCount}"
        return try {
            requireUserId()
            if (context != null) {
                val cached = UniCoreCacheManager.getCachedQuizImage(context, quiz.id, versionTag)
                if (cached != null && cached.isNotEmpty()) {
                    FirestoreQuotaTracker.recordCacheHit(1L)
                    return Result.success(cached)
                }
            }
            val snap = db.collection("quizzes").document(quiz.id).collection("assets").get().await()
            FirestoreQuotaTracker.recordRead("quizzes_assets", snap.size().toLong(), snap.metadata.isFromCache)
            val ordered = snap.documents
                .mapNotNull { doc ->
                    val idx = doc.getLong("chunkIndex") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                    val data = doc.getString("data") ?: return@mapNotNull null
                    idx to data
                }
                .sortedBy { it.first }
            if (ordered.isEmpty()) return Result.success(null)
            val fullBase64 = ordered.joinToString("") { it.second }
            val bytes = withContext(Dispatchers.IO) {
                Base64.decode(fullBase64, Base64.DEFAULT)
            }
            if (context != null && bytes.isNotEmpty()) {
                UniCoreCacheManager.putCachedQuizImage(context, quiz.id, versionTag, bytes)
            }
            Result.success(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteQuiz(quizId: String): Result<Unit> {
        val docPath = "quizzes/$quizId"
        return try {
            requireUserId()
            runCatching {
                db.collection("quizzes").document(quizId).collection("private").document("answer_key").delete().await()
            }
            runCatching {
                val assets = db.collection("quizzes").document(quizId).collection("assets").get().await()
                assets.documents.forEach { it.reference.delete().await() }
            }
            db.collection("quizzes").document(quizId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitQuizAttempt(
        quizId: String,
        quizTitle: String,
        selectedIndices: List<Int>,
        governance: UniCoreGovernanceRepository,
        archiveMonthKey: String? = null,
        archiveMonthLabel: String? = null
    ): Result<Unit> {
        var docPath = "quiz_attempts"
        return try {
            val uid = requireUserId()
            val attemptId = "${uid}_${quizId}"
            docPath = "quiz_attempts/$attemptId"
            val studentName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Student")
                .take(60)
                .ifBlank { "Student" }
                .let { if (it.length < 2) "Student" else it }

            val fallbackPair = archiveMonthPair(System.currentTimeMillis(), isArabic = false)
            val resolvedKey = archiveMonthKey?.takeIf { it.isNotBlank() } ?: fallbackPair.first
            val resolvedLabel = archiveMonthLabel?.takeIf { it.isNotBlank() } ?: fallbackPair.second

            db.collection("quiz_attempts").document(attemptId).set(
                mapOf(
                    "userId" to uid,
                    "studentName" to studentName,
                    "quizId" to quizId,
                    "quizTitle" to quizTitle.take(100),
                    "archiveMonthKey" to resolvedKey.take(16),
                    "archiveMonthLabel" to resolvedLabel.take(40),
                    "selectedIndices" to selectedIndices.map { it.toLong() },
                    "status" to "SUBMITTED",
                    "score" to 0L,
                    "graded" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            governance.logAuditEvent(
                action = "QUIZ_SUBMITTED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Student submitted quiz '$quizTitle' for verification."
            )
            incrementDailyCounter(uid, isAi = false)
            runCatching { touchStudentLastActive(uid) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelQuizForViolation(
        quizId: String,
        quizTitle: String,
        selectedIndices: List<Int>,
        reason: String,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "quiz_attempts"
        return try {
            val uid = requireUserId()
            val attemptId = "${uid}_${quizId}"
            docPath = "quiz_attempts/$attemptId"
            val studentName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Student")
                .take(60)
                .ifBlank { "Student" }
                .let { if (it.length < 2) "Student" else it }
            val cleanReason = InputValidator.sanitizeText(reason)
                .take(200)
                .ifBlank { "Left the application during an active quiz." }
                .let { if (it.length < 3) "Left app during quiz" else it }
            val safeIndices = if (selectedIndices.isNotEmpty()) {
                selectedIndices.map { it.toLong() }
            } else {
                listOf(0L)
            }

            db.collection("quiz_attempts").document(attemptId).set(
                mapOf(
                    "userId" to uid,
                    "studentName" to studentName,
                    "quizId" to quizId,
                    "quizTitle" to quizTitle.take(100),
                    "selectedIndices" to safeIndices,
                    "status" to "CANCELLED_VIOLATION",
                    "score" to 0L,
                    "graded" to true,
                    "cancellationReason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            governance.logAuditEvent(
                action = "QUIZ_VIOLATION_CANCELLED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Quiz '$quizTitle' cancelled for violation: $cleanReason"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resetCancelledAttemptAsSuperAdmin(
        attempt: QuizAttempt,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val docPath = "quiz_attempts/${attempt.id}"
        return try {
            requireUserId()
            db.collection("quiz_attempts").document(attempt.id).delete().await()
            governance.logAuditEvent(
                action = "QUIZ_VIOLATION_CANCELLED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Super Admin unlocked cancelled attempt for ${attempt.studentName}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun gradeQuizAttemptAsAdmin(
        attempt: QuizAttempt,
        governance: UniCoreGovernanceRepository
    ): Result<Int> {
        val docPath = "quiz_attempts/${attempt.id}"
        return try {
            val uid = requireUserId()
            val keySnap = db.collection("quizzes")
                .document(attempt.quizId)
                .collection("private")
                .document("answer_key")
                .get()
                .await()

            val answerKey = keySnap.toObject(QuizAnswerKey::class.java)
                ?: return Result.failure(IllegalStateException("Protected answer key not found."))

            val total = answerKey.correctIndices.size.coerceAtLeast(1)
            val correctCount = attempt.selectedIndices.zip(answerKey.correctIndices)
                .count { (sel, ans) -> sel == ans }
            val computedScore = ((correctCount * 100.0) / total).toInt().coerceIn(0, 100)

            db.collection("quiz_attempts").document(attempt.id).update(
                mapOf(
                    "score" to computedScore.toLong(),
                    "graded" to true,
                    "status" to "GRADED",
                    "gradedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            governance.logAuditEvent(
                action = "GRADE_FINALIZED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Admin finalized grade ($computedScore%) for student attempt."
            )
            governance.sendNotification(
                title = attempt.quizTitle,
                body = "Your quiz result is out: $computedScore%.",
                category = NotificationCategory.GRADE,
                targetUid = attempt.userId,
                targetRoute = "QUIZZES",
                targetEntityId = attempt.quizId
            )
            Result.success(computedScore)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchQuizAnswerKeyForReview(quizId: String): Result<QuizAnswerKey> {
        val docPath = "quizzes/$quizId/private/answer_key"
        return try {
            requireUserId()
            val snap = db.collection("quizzes")
                .document(quizId)
                .collection("private")
                .document("answer_key")
                .get()
                .await()
            val answerKey = snap.toObject(QuizAnswerKey::class.java)
                ?: return Result.failure(IllegalStateException("Answer key not found."))
            Result.success(answerKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordVerifiedFile(
        validated: SecureFileValidator.ValidatedFile,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "users/unknown/files"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("files").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "originalName" to validated.originalName,
                    "storedName" to validated.storedName,
                    "mimeType" to validated.mimeType,
                    "sizeBytes" to validated.sizeBytes,
                    "sha256Hex" to validated.sha256Hex,
                    "status" to "VERIFIED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            governance.logAuditEvent(
                action = "FILE_UPLOAD_VERIFIED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Sandboxed ${validated.mimeType} (${validated.sizeBytes}B) sha256=${validated.sha256Hex.take(12)}..."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVerifiedFile(context: Context, record: VerifiedFileRecord): Result<Unit> {
        val uid = requireUserId()
        val docPath = "users/$uid/files/${record.id}"
        return try {
            db.collection("users").document(uid).collection("files").document(record.id).delete().await()
            withContext(Dispatchers.IO) {
                val sandboxDir = File(context.filesDir, "secure_uploads")
                val localFile = File(sandboxDir, record.storedName)
                if (localFile.exists()) {
                    localFile.delete()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Academic Placement, Favorites & Personal Assignment Tracking ---

    suspend fun fetchStudentRosterPreview(rawStudentCode: String): Result<StudentRosterEntry?> {
        val code = ArabicNormalizer.normalizeStudentCode(rawStudentCode)
        if (code.length < 2) return Result.success(null)
        return try {
            requireUserId()
            val ref = db.collection("student_roster").document(code)
            val snap = try {
                ref.get(Source.SERVER).await()
            } catch (err: Exception) {
                if (err is CancellationException) throw err
                ref.get().await()
            }
            val entry = if (snap.exists()) snap.toObject(StudentRosterEntry::class.java) else null
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveUserAcademicPlacement(
        studentCode: String,
        enteredFullName: String? = null,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String,
        governance: UniCoreGovernanceRepository
    ): Result<UserProfile> {
        val cleanCode = ArabicNormalizer.normalizeStudentCode(studentCode)
        if (cleanCode.length < 2 || cleanCode.length > 40) {
            return Result.failure(UserValidationException("أدخل كود الطالب الجامعي الصحيح (رقمان على الأقل)."))
        }
        val cleanDept = when (val r = InputValidator.validateBoundedText(departmentName, "Department", 2, 80)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanYear = when (val r = InputValidator.validateBoundedText(academicYear, "Academic Year", 1, 40)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val cleanSection = when (val r = InputValidator.validateBoundedText(sectionName, "Section", 1, 40)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val uid = requireUserId()
        val rawNameForVerify = enteredFullName?.trim()?.takeIf { it.length >= 2 }
            ?: auth.currentUser?.displayName?.trim().orEmpty()
        val normEnteredName = ArabicNormalizer.normalizeArabicName(rawNameForVerify)
        if (normEnteredName.length < 2) {
            return Result.failure(UserValidationException("يرجى إدخال الاسم الكامل المطابق لكشف الكلية."))
        }
        val cleanDisplayName = InputValidator.sanitizeText(rawNameForVerify).take(60)
            .takeIf { it.length >= 2 } ?: "Student"
        val cleanDeptId = departmentId?.trim()?.takeIf { it.isNotBlank() && InputValidator.validateId(it) is InputValidator.ValidationResult.Valid } ?: ""
        val today = ZeroCostQuotaManager.currentUtcDayKey()

        val docPath = "users/$uid"
        return try {
            val rosterRef = db.collection("student_roster").document(cleanCode)
            val userRef = db.collection("users").document(uid)
            val nowMs = System.currentTimeMillis()

            val savedProfile = db.runTransaction { tx ->
                val rosterSnap = tx.get(rosterRef)
                val userSnap = tx.get(userRef)

                if (!rosterSnap.exists()) {
                    throw UserValidationException("كود الطالب ($cleanCode) غير مسجل في كشف الكلية. تواصل مع السوبر أدمن.")
                }
                val rosterNormName = rosterSnap.getString("normalizedName")
                    ?.let { ArabicNormalizer.normalizeArabicName(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?: ArabicNormalizer.normalizeArabicName(rosterSnap.getString("studentName").orEmpty())
                if (rosterNormName.isBlank() || rosterNormName != normEnteredName) {
                    throw UserValidationException("الاسم المدخل لا يطابق الاسم المسجل لهذا الكود في كشف الكلية.")
                }
                val existingClaimUid = rosterSnap.getString("claimedByUid")?.trim().orEmpty()
                if (existingClaimUid.isNotBlank() && existingClaimUid != uid) {
                    throw UserValidationException("هذا الكود الجامعي مستخدم ومرتبط بالفعل بحساب طالب آخر.")
                }

                tx.update(
                    rosterRef,
                    mapOf(
                        "claimedByUid" to uid,
                        "claimedAtMillis" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val sectionKey = ArabicNormalizer.normalizeSectionKey(cleanSection)
                if (!userSnap.exists()) {
                    val createPayload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "displayName" to cleanDisplayName,
                        "role" to UserRole.STUDENT.name,
                        "aiCallsToday" to 0L,
                        "writesToday" to 0L,
                        "quotaDayKey" to today,
                        "studentCode" to cleanCode,
                        "departmentId" to cleanDeptId,
                        "departmentName" to cleanDept,
                        "academicYear" to cleanYear,
                        "sectionName" to cleanSection,
                        "sectionKey" to sectionKey,
                        "placementCompleted" to true,
                        "lastActiveAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(userRef, createPayload)
                    UserProfile(
                        id = uid,
                        userId = uid,
                        displayName = cleanDisplayName,
                        role = UserRole.STUDENT.name,
                        quotaDayKey = today,
                        departmentId = cleanDeptId,
                        departmentName = cleanDept,
                        academicYear = cleanYear,
                        sectionName = cleanSection,
                        sectionKey = sectionKey,
                        studentCode = cleanCode,
                        placementCompleted = true,
                        lastActiveAtMillis = nowMs
                    )
                } else {
                    val existingData = userSnap.data.orEmpty()
                    val userUpdates = mutableMapOf<String, Any>(
                        "studentCode" to cleanCode,
                        "displayName" to cleanDisplayName,
                        "departmentId" to cleanDeptId,
                        "departmentName" to cleanDept,
                        "academicYear" to cleanYear,
                        "sectionName" to cleanSection,
                        "sectionKey" to sectionKey,
                        "placementCompleted" to true,
                        "lastActiveAtMillis" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (existingData["userId"] !is String) userUpdates["userId"] = uid
                    if (existingData["role"] !is String) userUpdates["role"] = UserRole.STUDENT.name
                    if (existingData["aiCallsToday"] !is Number) userUpdates["aiCallsToday"] = 0L
                    if (existingData["writesToday"] !is Number) userUpdates["writesToday"] = 0L
                    if (existingData["quotaDayKey"] !is String) userUpdates["quotaDayKey"] = today
                    if (existingData["createdAt"] == null) userUpdates["createdAt"] = FieldValue.serverTimestamp()
                    tx.update(userRef, userUpdates)

                    val baseProfile = userSnap.toObject(UserProfile::class.java) ?: UserProfile(userId = uid)
                    baseProfile.copy(
                        id = uid,
                        userId = uid,
                        displayName = cleanDisplayName,
                        departmentId = cleanDeptId,
                        departmentName = cleanDept,
                        academicYear = cleanYear,
                        sectionName = cleanSection,
                        sectionKey = sectionKey,
                        studentCode = cleanCode,
                        placementCompleted = true,
                        lastActiveAtMillis = nowMs
                    )
                }
            }.await()

            runCatching {
                governance.logAuditEvent(
                    action = "USER_SECTION_UPDATED",
                    severity = AuditSeverity.INFO,
                    targetPath = docPath,
                    details = "Verified code $cleanCode & saved placement: $cleanDept / $cleanYear / $cleanSection"
                )
            }
            Result.success(savedProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UserValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavoriteCourse(courseId: String, currentFavorites: List<String>): Result<Unit> {
        val uid = requireUserId()
        val docPath = "users/$uid"
        return try {
            val updated = if (courseId in currentFavorites) {
                currentFavorites.filterNot { it == courseId }
            } else {
                (currentFavorites + courseId).distinct().take(100)
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "favoriteCourseIds" to updated,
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

    suspend fun toggleAssignmentCompleted(assignmentId: String, currentCompleted: List<String>): Result<Unit> {
        val uid = requireUserId()
        val docPath = "users/$uid"
        return try {
            val updated = if (assignmentId in currentCompleted) {
                currentCompleted.filterNot { it == assignmentId }
            } else {
                (currentCompleted + assignmentId).distinct().take(200)
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "completedAssignmentIds" to updated,
                    "lastActiveAtMillis" to System.currentTimeMillis(),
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

    suspend fun toggleWatchedLecture(courseId: String, currentWatched: List<String>): Result<Unit> {
        val uid = requireUserId()
        val docPath = "users/$uid"
        return try {
            val updated = if (courseId in currentWatched) {
                currentWatched.filterNot { it == courseId }
            } else {
                (currentWatched + courseId).distinct().take(300)
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "watchedLectureIds" to updated,
                    "lastActiveAtMillis" to System.currentTimeMillis(),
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

    suspend fun markLectureWatchedIfNeeded(courseId: String, currentWatched: List<String>): Result<Unit> {
        if (courseId.isBlank()) return Result.success(Unit)
        if (courseId in currentWatched) {
            return touchStudentLastActive(requireUserId())
        }
        val uid = requireUserId()
        val docPath = "users/$uid"
        return try {
            val updated = (currentWatched + courseId).distinct().take(300)
            db.collection("users").document(uid).update(
                mapOf(
                    "watchedLectureIds" to updated,
                    "lastActiveAtMillis" to System.currentTimeMillis(),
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

    private suspend fun touchStudentLastActive(uid: String): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        val prevMs = lastHeartbeatWriteMs[uid] ?: 0L
        if (nowMs - prevMs < HEARTBEAT_COOLDOWN_MS) {
            FirestoreQuotaTracker.recordSkippedHeartbeat()
            return Result.success(Unit)
        }
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "lastActiveAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            lastHeartbeatWriteMs[uid] = nowMs
            FirestoreQuotaTracker.recordWrite(1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    // --- Built-in UniCore Assignments & Student Submissions ---

    fun observeAssignments(isAdmin: Boolean, studentYear: String = ""): Flow<List<AssignmentItem>> = flow {
        val uid = requireUserId()
        val path = "assignments"
        val cleanYear = studentYear.trim()
        val query = when {
            isAdmin -> db.collection(path).limit(120)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("ownerUid", "ALL")
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(120)
            else -> db.collection(path)
                .whereEqualTo("ownerUid", "ALL")
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(120)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(AssignmentItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { isAdmin || it.published }
                        .sortedBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAssignmentSubmissions(isStaff: Boolean): Flow<List<AssignmentSubmission>> = flow {
        val uid = requireUserId()
        val path = "assignment_submissions"
        val query = if (isStaff) {
            db.collection(path).limit(120)
        } else {
            db.collection(path).whereEqualTo("userId", uid).limit(120)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(AssignmentSubmission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createAssignment(
        title: String,
        description: String,
        dueAtMillis: Long,
        maxPoints: Int = 100,
        courseId: String? = null,
        courseTitle: String? = null,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null,
        attachmentName: String? = null,
        attachmentMimeType: String? = null,
        attachmentBase64: String? = null,
        videoUrl: String? = null,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "assignments"
        return try {
            val uid = requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Assignment title", 2, 120)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            ProfanityFilter.assertCleanText(description)
            if (InputValidator.containsInjectionPayload(description)) {
                return Result.failure(UserValidationException("Description contains disallowed syntax."))
            }
            val cleanDesc = InputValidator.sanitizeText(description).take(800)
            val cleanVideoUrl = when (val r = InputValidator.validateOptionalHttpsUrl(videoUrl)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            if (!attachmentBase64.isNullOrBlank()) {
                if (attachmentBase64.length > 700_000) {
                    return Result.failure(UserValidationException("Assignment attachment must be under 500 KB."))
                }
                if (attachmentMimeType !in listOf("application/pdf", "image/png", "image/jpeg")) {
                    return Result.failure(UserValidationException("Unsupported attachment format. Use PDF, PNG, or JPG."))
                }
            }

            val creatorName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Instructor")
                .take(60).ifBlank { "Instructor" }.let { if (it.length < 2) "Instructor" else it }
            val safeYear = sanitizeYearOrAll(academicYear)
            val safeMaxPoints = maxPoints.coerceIn(1, 1000).toLong()

            val docRef = db.collection("assignments").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "academicYear" to safeYear,
                "dueAtMillis" to dueAtMillis.coerceAtLeast(0L),
                "maxPoints" to safeMaxPoints,
                "sourceType" to "APP",
                "ownerUid" to "ALL",
                "published" to true,
                "createdBy" to uid,
                "createdByName" to creatorName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!courseId.isNullOrBlank()) payload["courseId"] = courseId
            if (!courseTitle.isNullOrBlank()) payload["courseTitle"] = InputValidator.sanitizeText(courseTitle).take(100)
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            if (!sectionName.isNullOrBlank()) payload["sectionName"] = InputValidator.sanitizeText(sectionName).take(40)
            if (cleanVideoUrl != null) payload["videoUrl"] = cleanVideoUrl
            if (!attachmentBase64.isNullOrBlank() && !attachmentMimeType.isNullOrBlank()) {
                payload["attachmentBase64"] = attachmentBase64
                payload["attachmentMimeType"] = attachmentMimeType
                payload["attachmentName"] = (attachmentName ?: "attachment").take(140)
            }

            docRef.set(payload).await()
            incrementDailyCounter(uid, isAi = false)

            governance.logAuditEvent(
                action = "ASSIGNMENT_CREATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Published built-in assignment '$cleanTitle' ($safeMaxPoints pts)."
            )
            governance.sendNotification(
                title = cleanTitle,
                body = "New assignment posted${if (!courseTitle.isNullOrBlank()) " ($courseTitle)" else ""}. Check deadlines & submit in UniCore.",
                category = NotificationCategory.ASSIGNMENT,
                targetUid = "ALL",
                targetDepartmentId = departmentId,
                targetDepartmentName = departmentName,
                targetYear = safeYear,
                targetSection = sectionName,
                targetRoute = "ASSIGNMENTS",
                targetEntityId = docRef.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitAssignmentWork(
        assignment: AssignmentItem,
        rawAnswerText: String,
        attachmentName: String?,
        attachmentMimeType: String?,
        attachmentBase64: String?,
        currentCompleted: List<String>,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "assignment_submissions"
        return try {
            val uid = requireUserId()
            ProfanityFilter.assertCleanText(rawAnswerText)
            if (InputValidator.containsInjectionPayload(rawAnswerText)) {
                return Result.failure(UserValidationException("Submission text contains disallowed syntax."))
            }
            val cleanText = InputValidator.sanitizeText(rawAnswerText).take(3000)
            if (cleanText.isBlank() && attachmentBase64.isNullOrBlank()) {
                return Result.failure(UserValidationException("Enter an answer or attach a PDF/image file."))
            }
            if (!attachmentBase64.isNullOrBlank()) {
                if (attachmentBase64.length > 700_000) {
                    return Result.failure(UserValidationException("Attachment must be under 500 KB."))
                }
                if (attachmentMimeType !in listOf("application/pdf", "image/png", "image/jpeg")) {
                    return Result.failure(UserValidationException("Unsupported file format. Use PDF, PNG, or JPG."))
                }
            }

            val studentName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Student")
                .take(60).ifBlank { "Student" }.let { if (it.length < 2) "Student" else it }
            val subId = "${uid}_${assignment.id}"
            docPath = "assignment_submissions/$subId"

            val payload = mutableMapOf<String, Any>(
                "assignmentId" to assignment.id,
                "assignmentTitle" to assignment.title.take(120).ifBlank { "Assignment" },
                "userId" to uid,
                "studentName" to studentName,
                "answerText" to cleanText,
                "maxPoints" to assignment.maxPoints.coerceIn(1L, 1000L),
                "status" to "SUBMITTED",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!assignment.courseId.isNullOrBlank()) payload["courseId"] = assignment.courseId
            if (!assignment.courseTitle.isNullOrBlank()) payload["courseTitle"] = InputValidator.sanitizeText(assignment.courseTitle).take(100)
            if (!assignment.academicYear.isNullOrBlank()) payload["academicYear"] = InputValidator.sanitizeText(assignment.academicYear).take(40)
            if (!assignment.sectionName.isNullOrBlank()) payload["sectionName"] = InputValidator.sanitizeText(assignment.sectionName).take(40)
            if (!attachmentBase64.isNullOrBlank() && !attachmentMimeType.isNullOrBlank()) {
                payload["attachmentBase64"] = attachmentBase64
                payload["attachmentMimeType"] = attachmentMimeType
                payload["attachmentName"] = (attachmentName ?: "submission").take(140)
            }

            db.collection("assignment_submissions").document(subId).set(payload).await()
            incrementDailyCounter(uid, isAi = false)
            if (assignment.id !in currentCompleted) {
                runCatching { toggleAssignmentCompleted(assignment.id, currentCompleted) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun gradeAssignmentSubmission(
        submission: AssignmentSubmission,
        score: Int,
        feedback: String,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val docPath = "assignment_submissions/${submission.id}"
        return try {
            val uid = requireUserId()
            val maxPts = submission.maxPoints.coerceIn(1L, 1000L).toInt()
            val safeScore = score.coerceIn(0, maxPts)
            ProfanityFilter.assertCleanText(feedback)
            val cleanFeedback = InputValidator.sanitizeText(feedback).take(800)

            val updates = mutableMapOf<String, Any>(
                "status" to "GRADED",
                "score" to safeScore.toLong(),
                "maxPoints" to maxPts.toLong(),
                "gradedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanFeedback.isNotBlank()) updates["feedback"] = cleanFeedback

            db.collection("assignment_submissions").document(submission.id).update(updates).await()
            governance.logAuditEvent(
                action = "ASSIGNMENT_GRADED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Graded '${submission.assignmentTitle}' ($safeScore/$maxPts) for ${submission.studentName}."
            )
            governance.sendNotification(
                title = submission.assignmentTitle,
                body = "Your assignment grade is out: $safeScore/$maxPts${if (cleanFeedback.isNotBlank()) " — $cleanFeedback" else ""}",
                category = NotificationCategory.GRADE,
                targetUid = submission.userId,
                targetRoute = "ASSIGNMENTS",
                targetEntityId = submission.assignmentId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAssignment(assignmentId: String): Result<Unit> {
        val docPath = "assignments/$assignmentId"
        return try {
            requireUserId()
            db.collection("assignments").document(assignmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Section Schedule ---

    fun observeScheduleItems(isAdmin: Boolean, studentYear: String = ""): Flow<List<ScheduleItem>> = flow {
        val uid = requireUserId()
        val path = "schedule_items"
        val cleanYear = studentYear.trim()
        val cacheKey = "schedule_${uid}_${isAdmin}_$cleanYear"
        val query = when {
            isAdmin -> db.collection(path).limit(150)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(150)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(150)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    val list = snap.toObjects(ScheduleItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<ScheduleItem> { it.dayOfWeek }.thenBy { it.startTimeText })
                    putCachedTtlList(cacheKey, list)
                    list
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun fetchScheduleItemsCached(isAdmin: Boolean, studentYear: String = ""): Flow<List<ScheduleItem>> = flow {
        val uid = requireUserId()
        val path = "schedule_items"
        val cleanYear = studentYear.trim()
        val cacheKey = "schedule_${uid}_${isAdmin}_$cleanYear"
        getCachedTtlList<ScheduleItem>(cacheKey)?.let { cached ->
            emit(cached)
            return@flow
        }
        val query = when {
            isAdmin -> db.collection(path).limit(150)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(150)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(150)
        }
        try {
            val snap = query.get().await()
            FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
            val list = snap.toObjects(ScheduleItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedWith(compareBy<ScheduleItem> { it.dayOfWeek }.thenBy { it.startTimeText })
            putCachedTtlList(cacheKey, list)
            emit(list)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            unwrapAndLog(error, OperationType.LIST, path, uid)
            throw error
        }
    }

    fun getPeekScheduleItemsCached(isAdmin: Boolean, studentYear: String = ""): List<ScheduleItem>? {
        val uid = auth.currentUser?.uid ?: return null
        val cacheKey = "schedule_${uid}_${isAdmin}_${studentYear.trim()}"
        return getCachedTtlList(cacheKey)
    }

    suspend fun createScheduleItem(
        title: String,
        itemType: ScheduleItemType,
        dayOfWeek: Int,
        startTimeText: String,
        endTimeText: String,
        locationOrMode: String,
        instructorName: String?,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        courseId: String?,
        videoUrl: String?,
        dueAtMillis: Long = 0L,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "schedule_items"
        return try {
            val uid = requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Schedule title", 2, 120)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanStart = when (val r = InputValidator.validateBoundedText(startTimeText, "Start time", 1, 20)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanEnd = when (val r = InputValidator.validateBoundedText(endTimeText, "End time", 1, 20)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanLocation = when (val r = InputValidator.validateBoundedText(locationOrMode, "Location / Hall", 1, 100)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanVideo = when (val r = InputValidator.validateOptionalHttpsUrl(videoUrl)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }

            val docRef = db.collection("schedule_items").document()
            docPath = docRef.path
            val safeYear = sanitizeYearOrAll(academicYear)
            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "itemType" to itemType.name,
                "dayOfWeek" to dayOfWeek.coerceIn(0, 6).toLong(),
                "startTimeText" to cleanStart,
                "endTimeText" to cleanEnd,
                "locationOrMode" to cleanLocation,
                "academicYear" to safeYear,
                "published" to true,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!instructorName.isNullOrBlank()) {
                payload["instructorName"] = InputValidator.sanitizeText(instructorName).take(60)
            }
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            if (!sectionName.isNullOrBlank()) {
                val cleanSec = InputValidator.sanitizeText(sectionName).take(40)
                payload["sectionName"] = cleanSec
                payload["sectionKey"] = ArabicNormalizer.normalizeSectionKey(cleanSec)
            } else {
                payload["sectionKey"] = "ALL"
            }
            if (!courseId.isNullOrBlank()) payload["courseId"] = courseId
            if (cleanVideo != null) payload["videoUrl"] = cleanVideo
            if (dueAtMillis > 0L) payload["dueAtMillis"] = dueAtMillis

            docRef.set(payload).await()
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "SCHEDULE_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Added schedule entry '$cleanTitle' (${itemType.name})."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun bulkImportScheduleItems(
        rows: List<ImportedScheduleRow>,
        departments: List<AcademicDepartment>,
        courses: List<Course>,
        governance: UniCoreGovernanceRepository
    ): Result<Int> {
        if (rows.isEmpty()) {
            return Result.failure(UserValidationException("لا توجد صفوف صالحة في ملف أو رابط الجدول."))
        }
        return try {
            val uid = requireUserId()
            var count = 0
            val chunks = rows.chunked(350)
            for (batchRows in chunks) {
                val batch = db.batch()
                for (row in batchRows) {
                    val docRef = db.collection("schedule_items").document()
                    val matchedDept = row.departmentName?.let { dName ->
                        val normD = ArabicNormalizer.normalizeArabicName(dName)
                        departments.firstOrNull { ArabicNormalizer.normalizeArabicName(it.name) == normD }
                    }
                    val matchedCourse = courses.firstOrNull {
                        ArabicNormalizer.normalizeArabicName(it.title) == ArabicNormalizer.normalizeArabicName(row.title)
                    }
                    val safeYear = sanitizeYearOrAll(row.academicYear)
                    val payload = mutableMapOf<String, Any>(
                        "title" to InputValidator.sanitizeText(row.title).take(120),
                        "itemType" to row.itemType.name,
                        "dayOfWeek" to row.dayOfWeek.coerceIn(0, 6).toLong(),
                        "startTimeText" to InputValidator.sanitizeText(row.startTimeText).take(20).ifBlank { "09:00" },
                        "endTimeText" to InputValidator.sanitizeText(row.endTimeText).take(20).ifBlank { "11:00" },
                        "locationOrMode" to InputValidator.sanitizeText(row.locationOrMode).take(100).ifBlank { "Hall" },
                        "academicYear" to safeYear,
                        "published" to true,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!row.instructorName.isNullOrBlank()) {
                        payload["instructorName"] = InputValidator.sanitizeText(row.instructorName).take(60)
                    }
                    if (matchedDept != null) payload["departmentId"] = matchedDept.id
                    if (!row.departmentName.isNullOrBlank()) {
                        payload["departmentName"] = InputValidator.sanitizeText(row.departmentName).take(80)
                    }
                    if (!row.sectionName.isNullOrBlank()) {
                        val cleanSec = InputValidator.sanitizeText(row.sectionName).take(40)
                        payload["sectionName"] = cleanSec
                        payload["sectionKey"] = ArabicNormalizer.normalizeSectionKey(cleanSec)
                    } else {
                        payload["sectionKey"] = "ALL"
                    }
                    if (matchedCourse != null) payload["courseId"] = matchedCourse.id
                    if (!row.videoUrl.isNullOrBlank()) {
                        val validUrl = InputValidator.validateOptionalHttpsUrl(row.videoUrl)
                        if (validUrl is InputValidator.ValidationResult.Valid && validUrl.value != null) {
                            payload["videoUrl"] = validUrl.value
                        }
                    }
                    batch.set(docRef, payload)
                    count++
                }
                batch.commit().await()
            }
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "SCHEDULE_IMPORTED",
                severity = AuditSeverity.INFO,
                targetPath = "schedule_items",
                details = "Imported $count schedule slots."
            )
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "schedule_items")
            Result.failure(e)
        }
    }

    private data class DownloadedSpreadsheetPayload(
        val sourceUrl: String,
        val contentType: String,
        val bytes: ByteArray
    )

    private val spreadsheetHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host.lowercase(Locale.ROOT)
                val blockedRedirectHost = host in setOf("localhost", "127.0.0.1", "0.0.0.0", "169.254.169.254", "::1") ||
                    host.startsWith("10.") ||
                    host.startsWith("192.168.") ||
                    Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host) ||
                    host.endsWith(".local") ||
                    host.endsWith(".internal")
                if (!req.url.isHttps || blockedRedirectHost) {
                    throw UserValidationException("تم حظر إعادة توجيه غير آمنة في الرابط.")
                }
                chain.proceed(req)
            }
            .build()
    }

    private fun downloadSpreadsheetUrlBytes(
        rawUrl: String,
        acceptHeader: String,
        emptyPromptMessage: String
    ): DownloadedSpreadsheetPayload {
        val candidates = XlsxHelper.buildScheduleImportCandidates(rawUrl)
        if (candidates.isEmpty()) {
            throw UserValidationException(emptyPromptMessage)
        }
        val validCandidates = mutableListOf<String>()
        var firstValidationReason: String? = null
        for (candidate in candidates) {
            when (val r = InputValidator.validateOptionalHttpsUrl(candidate)) {
                is InputValidator.ValidationResult.Valid -> r.value?.let { validCandidates.add(it) }
                is InputValidator.ValidationResult.Invalid -> {
                    if (firstValidationReason == null) firstValidationReason = r.reason
                }
            }
        }
        if (validCandidates.isEmpty()) {
            throw UserValidationException(firstValidationReason ?: emptyPromptMessage)
        }

        var lastHttpCode: Int? = null
        var sawLoginWall = false
        var sawHtmlPage = false
        var lastException: Exception? = null

        for (candidateUrl in validCandidates) {
            try {
                val request = Request.Builder()
                    .url(candidateUrl)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
                    )
                    .header("Accept", acceptHeader)
                    .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
                    .build()

                spreadsheetHttpClient.newCall(request).execute().use { response ->
                    val finalUrl = response.request.url.toString()
                    val finalHost = response.request.url.host.lowercase(Locale.ROOT)
                    if (finalHost.contains("accounts.google.com") ||
                        finalUrl.contains("ServiceLogin", ignoreCase = true)
                    ) {
                        sawLoginWall = true
                        lastHttpCode = response.code
                        return@use
                    }
                    if (!response.isSuccessful) {
                        lastHttpCode = response.code
                        return@use
                    }
                    val bodyBytes = response.body?.bytes() ?: ByteArray(0)
                    if (bodyBytes.isEmpty()) return@use
                    val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    val isZip = bodyBytes.size >= 4 &&
                        bodyBytes[0] == 0x50.toByte() &&
                        bodyBytes[1] == 0x4B.toByte()
                    if (!isZip) {
                        val prefix = bodyBytes.copyOfRange(0, minOf(1024, bodyBytes.size))
                            .toString(Charsets.UTF_8)
                            .trimStart()
                        val looksLikeHtml = contentType.contains("text/html") ||
                            prefix.startsWith("<!doctype", ignoreCase = true) ||
                            prefix.startsWith("<html", ignoreCase = true)
                        if (looksLikeHtml) {
                            sawHtmlPage = true
                            if (prefix.contains("accounts.google.com", ignoreCase = true) ||
                                prefix.contains("ServiceLogin", ignoreCase = true) ||
                                prefix.contains("Request access", ignoreCase = true) ||
                                prefix.contains("Sign in", ignoreCase = true)
                            ) {
                                sawLoginWall = true
                            }
                            return@use
                        }
                    }
                    return DownloadedSpreadsheetPayload(
                        sourceUrl = finalUrl.ifBlank { candidateUrl },
                        contentType = contentType,
                        bytes = bodyBytes
                    )
                }
            } catch (e: UserValidationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
            }
        }

        val isGoogleLink = rawUrl.contains("docs.google.com", ignoreCase = true) ||
            rawUrl.contains("drive.google.com", ignoreCase = true)
        when {
            lastHttpCode == 401 || lastHttpCode == 403 || sawLoginWall -> {
                val statusLabel = lastHttpCode?.let { "HTTP $it" } ?: "مطلوب تسجيل دخول"
                if (isGoogleLink) {
                    throw UserValidationException(
                        "الشيت غير مفتوح للعامة ($statusLabel). في Google Sheets افتح: مشاركة (Share) ← أي شخص لديه الرابط (Anyone with the link) بصلاحية عارض (Viewer)، ثم أعد المحاولة."
                    )
                } else {
                    throw UserValidationException(
                        "الرابط يتطلب صلاحية وصول ($statusLabel). اجعل الملف متاحاً للعامة بدون تسجيل دخول ثم أعد المحاولة."
                    )
                }
            }
            lastHttpCode != null -> {
                throw UserValidationException("تعذر جلب الجدول من الرابط (HTTP $lastHttpCode). تأكد من صحة الرابط ومن صلاحية مشاركته للعامة.")
            }
            sawHtmlPage -> {
                throw UserValidationException(
                    "الرابط يعرض صفحة ويب (HTML) بدلاً من بيانات الجدول. في Google Sheets اختر: مشاركة ← أي شخص لديه الرابط (Viewer) أو ملف ← مشاركة ← نشر على الويب بصيغة CSV."
                )
            }
            lastException != null -> throw lastException
            else -> throw UserValidationException("تعذر قراءة الجدول من الرابط. تأكد أن الملف متاح للعامة بصيغة CSV أو Excel.")
        }
    }

    suspend fun syncScheduleFromUrl(
        rawUrl: String,
        departments: List<AcademicDepartment>,
        courses: List<Course>,
        governance: UniCoreGovernanceRepository
    ): Result<Int> {
        return try {
            val rows = withContext(Dispatchers.IO) {
                val downloaded = downloadSpreadsheetUrlBytes(
                    rawUrl = rawUrl,
                    acceptHeader = "text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,*/*",
                    emptyPromptMessage = "أدخل رابط جدول CSV / Google Sheet أولاً."
                )
                val parsed = downloaded.bytes.inputStream().use { stream ->
                    XlsxHelper.readSpreadsheetStream(stream, downloaded.contentType.ifBlank { downloaded.sourceUrl })
                }
                XlsxHelper.parseScheduleRows(parsed)
            }
            bulkImportScheduleItems(rows, departments, courses, governance)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UserValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(UserValidationException("تعذر قراءة الجدول من الرابط. تأكد أن الملف متاح للعامة بصيغة CSV أو Excel."))
        }
    }

    // --- Cohort Consolidated Weekly Timetable (Single-Read Spark Optimization + 60m TTL Cache) ---

    data class TimetableLoadResult(
        val bundles: List<ScheduleTimetable>,
        val isFromCache: Boolean,
        val isBundledFallback: Boolean,
        val cachedAtMillis: Long
    )

    suspend fun fetchScheduleTimetables(
        context: Context,
        isStaff: Boolean,
        studentProfile: UserProfile?,
        forceServer: Boolean = false
    ): Result<TimetableLoadResult> {
        return try {
            val uid = requireUserId()
            val cleanYear = studentProfile?.academicYear?.trim().orEmpty()
            val cleanSectionKey = studentProfile?.sectionKey?.trim().orEmpty()
            val cleanSectionName = studentProfile?.sectionName?.trim().orEmpty()
            val cleanDeptId = studentProfile?.departmentId?.trim().orEmpty()
            val cleanDeptName = studentProfile?.departmentName?.trim().orEmpty()
            val cacheScopeKey = if (isStaff) {
                "staff"
            } else {
                val secToken = cleanSectionKey.ifBlank {
                    ArabicNormalizer.normalizeSectionKey(cleanSectionName)
                }
                "${cleanYear.ifBlank { "ALL" }}_${cleanDeptName.ifBlank { "ALL" }}_$secToken"
            }

            if (!forceServer) {
                UniCoreCacheManager.loadTimetableSnapshot(context, cacheScopeKey)?.let { cached ->
                    return Result.success(
                        TimetableLoadResult(
                            bundles = cached.bundles,
                            isFromCache = true,
                            isBundledFallback = cached.bundles.any { it.isBundledFallback },
                            cachedAtMillis = cached.cachedAtMillis
                        )
                    )
                }
            }

            val path = "schedule_timetables"
            val bundles = if (isStaff) {
                val snap = db.collection(path).limit(20).get().await()
                FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
                snap.documents.mapNotNull { doc ->
                    parseScheduleTimetableDoc(doc)
                }
            } else if (cleanYear.isBlank()) {
                emptyList()
            } else {
                val scopeToken = if (cleanSectionKey.isNotBlank()) {
                    "${cleanYear}__$cleanSectionKey"
                } else {
                    "${cleanYear}__ALL"
                }
                val snap = db.collection(path)
                    .whereArrayContains("allowedScopeKeys", scopeToken)
                    .limit(10)
                    .get()
                    .await()
                FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
                snap.documents.mapNotNull { doc ->
                    parseScheduleTimetableDoc(doc)
                }.filter { tt ->
                    tt.published &&
                        AcademicScopeFilter.matchesStudentScope(
                            userProfile = studentProfile,
                            userRole = UserRole.STUDENT,
                            itemDeptId = tt.departmentId,
                            itemDeptName = tt.departmentName,
                            itemYear = tt.academicYear,
                            itemSection = "ALL"
                        )
                }
            }

            val nowMs = System.currentTimeMillis()
            if (bundles.isNotEmpty()) {
                UniCoreCacheManager.saveTimetableSnapshot(context, cacheScopeKey, bundles, nowMs)
                return Result.success(
                    TimetableLoadResult(
                        bundles = bundles,
                        isFromCache = false,
                        isBundledFallback = false,
                        cachedAtMillis = nowMs
                    )
                )
            }

            val eligibleForOfficialFallback = isStaff ||
                studentProfile?.placementCompleted != true ||
                (
                    ArabicNormalizer.yearsMatch(cleanYear.ifBlank { RenewableEnergyTimetablePreset.ACADEMIC_YEAR }, RenewableEnergyTimetablePreset.ACADEMIC_YEAR) &&
                        (cleanDeptName.isBlank() || ArabicNormalizer.departmentsMatch(cleanDeptName, RenewableEnergyTimetablePreset.DEPARTMENT_NAME)) &&
                        (cleanSectionName.isBlank() || ArabicNormalizer.sectionsMatch(cleanSectionName, RenewableEnergyTimetablePreset.SECTION_SCOPE))
                    )
            val fallbackBundles = if (eligibleForOfficialFallback) {
                listOf(RenewableEnergyTimetablePreset.buildDefaultTimetable())
            } else {
                emptyList()
            }
            if (fallbackBundles.isNotEmpty()) {
                UniCoreCacheManager.saveTimetableSnapshot(context, cacheScopeKey, fallbackBundles, nowMs)
            }
            Result.success(
                TimetableLoadResult(
                    bundles = fallbackBundles,
                    isFromCache = false,
                    isBundledFallback = fallbackBundles.isNotEmpty(),
                    cachedAtMillis = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "schedule_timetables")
            Result.failure(e)
        }
    }

    private fun parseScheduleTimetableDoc(doc: DocumentSnapshot): ScheduleTimetable? {
        if (!doc.exists()) return null
        val rawEntries = (doc.get("entries") as? List<*>) ?: emptyList<Any?>()
        val parsedSlots = rawEntries.mapIndexedNotNull { idx, item ->
            val m = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val subject = (m["subject"] as? String)?.trim().orEmpty()
            if (subject.isBlank()) return@mapIndexedNotNull null
            TimetableSlot(
                academicYear = (m["academicYear"] as? String).orEmpty(),
                departmentName = (m["departmentName"] as? String).orEmpty(),
                sectionScope = (m["sectionScope"] as? String).orEmpty().ifBlank { "ALL" },
                sectionKey = (m["sectionKey"] as? String).orEmpty().ifBlank {
                    ArabicNormalizer.normalizeSectionKey(m["sectionScope"] as? String)
                },
                dayOfWeek = (m["dayOfWeek"] as? Number)?.toInt() ?: 0,
                dayName = (m["dayName"] as? String).orEmpty().ifBlank { "Saturday" },
                slotType = (m["slotType"] as? String).orEmpty().ifBlank { ScheduleItemType.LECTURE.name },
                subject = subject,
                instructorName = (m["instructorName"] as? String).orEmpty().ifBlank { "-" },
                roomOrLab = (m["roomOrLab"] as? String).orEmpty().ifBlank { "-" },
                startTimeText = (m["startTimeText"] as? String).orEmpty(),
                endTimeText = (m["endTimeText"] as? String).orEmpty(),
                orderIndex = (m["orderIndex"] as? Number)?.toInt() ?: idx
            )
        }.sortedWith(compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.orderIndex })

        val allowedKeys = (doc.get("allowedScopeKeys") as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()

        return ScheduleTimetable(
            id = doc.id,
            title = doc.getString("title").orEmpty(),
            universitySubtitle = doc.getString("universitySubtitle").orEmpty(),
            departmentId = doc.getString("departmentId")?.takeIf { it.isNotBlank() },
            departmentName = doc.getString("departmentName").orEmpty(),
            academicYear = doc.getString("academicYear").orEmpty(),
            academicSeason = doc.getString("academicSeason").orEmpty(),
            sectionScope = doc.getString("sectionScope").orEmpty().ifBlank { "ALL" },
            sectionKey = doc.getString("sectionKey").orEmpty().ifBlank { "ALL" },
            allowedScopeKeys = allowedKeys,
            entries = parsedSlots,
            totalPeriods = (doc.getLong("totalPeriods") ?: parsedSlots.size.toLong()).toInt(),
            version = doc.getLong("version") ?: 1L,
            published = doc.getBoolean("published") ?: true,
            createdBy = doc.getString("createdBy").orEmpty(),
            updatedBy = doc.getString("updatedBy").orEmpty(),
            updatedByName = doc.getString("updatedByName").orEmpty(),
            isBundledFallback = false,
            createdAt = doc.getTimestamp("createdAt"),
            updatedAt = doc.getTimestamp("updatedAt")
        )
    }

    suspend fun fetchTimetablePayloadFromUrl(
        rawUrl: String,
        defaultDepartment: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        defaultYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        defaultSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        defaultSectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ): Result<com.example.util.ParsedTimetablePayload> {
        return try {
            val payload = withContext(Dispatchers.IO) {
                val downloaded = downloadSpreadsheetUrlBytes(
                    rawUrl = rawUrl,
                    acceptHeader = "application/json,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,*/*",
                    emptyPromptMessage = "أدخل رابط جدول CSV / JSON / Google Sheet أولاً."
                )
                val isZip = downloaded.bytes.size >= 4 &&
                    downloaded.bytes[0] == 0x50.toByte() &&
                    downloaded.bytes[1] == 0x4B.toByte()
                if (isZip || downloaded.contentType.contains("spreadsheetml") ||
                    downloaded.sourceUrl.lowercase(Locale.ROOT).endsWith(".xlsx")
                ) {
                    val rows = XlsxHelper.readSpreadsheetStream(
                        java.io.ByteArrayInputStream(downloaded.bytes),
                        downloaded.contentType.ifBlank { downloaded.sourceUrl }
                    )
                    XlsxHelper.parseTimetableFromRows(rows, defaultDepartment, defaultYear, defaultSeason, defaultSectionScope)
                } else {
                    val text = downloaded.bytes.toString(Charsets.UTF_8)
                    XlsxHelper.parseTimetableInput(text, defaultDepartment, defaultYear, defaultSeason, defaultSectionScope)
                }
            }
            if (payload.entries.isEmpty()) {
                Result.failure(UserValidationException("لم يتم العثور على حصص صالحة داخل الملف أو الرابط."))
            } else {
                Result.success(payload)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UserValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(UserValidationException("تعذر قراءة الجدول من الرابط. تأكد أن الملف متاح للعامة بصيغة CSV أو JSON أو XLSX."))
        }
    }

    suspend fun publishScheduleTimetableAsSuperAdmin(
        context: Context,
        timetableId: String = RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID,
        title: String,
        universitySubtitle: String,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        academicSeason: String,
        sectionScope: String,
        entries: List<TimetableSlot>,
        updatedByName: String,
        published: Boolean = true,
        governance: UniCoreGovernanceRepository
    ): Result<ScheduleTimetable> {
        val safeId = timetableId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
            .ifBlank { RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID }
        val docPath = "schedule_timetables/$safeId"
        return try {
            val uid = requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Timetable title", 2, 160)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanDept = when (val r = InputValidator.validateBoundedText(departmentName, "Department", 2, 80)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanYear = when (val r = InputValidator.validateBoundedText(academicYear, "Academic year", 1, 40)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanSeason = InputValidator.sanitizeText(academicSeason).take(30).ifBlank { "2026–2027" }
            if (entries.isEmpty()) {
                return Result.failure(UserValidationException("الجدول لا يحتوي على أي حصص أو محاضرات صالحة."))
            }
            val boundedSlots = entries.take(120).mapIndexed { idx, slot ->
                val scopeText = InputValidator.sanitizeText(slot.sectionScope).take(60).ifBlank { "ALL" }
                slot.copy(
                    academicYear = InputValidator.sanitizeText(slot.academicYear).ifBlank { cleanYear }.take(40),
                    departmentName = InputValidator.sanitizeText(slot.departmentName).ifBlank { cleanDept }.take(80),
                    sectionScope = scopeText,
                    sectionKey = ArabicNormalizer.normalizeSectionKey(scopeText),
                    dayOfWeek = slot.dayOfWeek.coerceIn(0, 6),
                    subject = InputValidator.sanitizeText(slot.subject).take(120).ifBlank { "Course" },
                    instructorName = InputValidator.sanitizeText(slot.instructorName).take(100).ifBlank { "-" },
                    roomOrLab = InputValidator.sanitizeText(slot.roomOrLab).take(100).ifBlank { "-" },
                    orderIndex = idx
                )
            }
            val cleanScope = InputValidator.sanitizeText(sectionScope).take(60).ifBlank { "ALL" }
            val scopeUnion = LinkedHashSet<String>()
            if (published) {
                scopeUnion.addAll(ArabicNormalizer.expandSectionScopeKeys(cleanYear, cleanScope))
                boundedSlots.forEach { slot ->
                    if (scopeUnion.size < 30) {
                        ArabicNormalizer.expandSectionScopeKeys(cleanYear, slot.sectionScope).forEach { token ->
                            if (scopeUnion.size < 30) scopeUnion.add(token)
                        }
                    }
                }
            }
            val allowedScopeKeys = scopeUnion.toList()
            val entryMaps = boundedSlots.map { slot ->
                mapOf(
                    "academicYear" to slot.academicYear,
                    "departmentName" to slot.departmentName,
                    "sectionScope" to slot.sectionScope,
                    "sectionKey" to slot.sectionKey,
                    "dayOfWeek" to slot.dayOfWeek,
                    "dayName" to slot.dayName,
                    "slotType" to slot.slotType,
                    "subject" to slot.subject,
                    "instructorName" to slot.instructorName,
                    "roomOrLab" to slot.roomOrLab,
                    "startTimeText" to slot.startTimeText,
                    "endTimeText" to slot.endTimeText,
                    "orderIndex" to slot.orderIndex
                )
            }
            val cleanUpdater = InputValidator.sanitizeText(updatedByName).take(80).ifBlank { "Super Admin" }
            val cleanSubtitle = InputValidator.sanitizeText(universitySubtitle).take(180)
            val sectionKey = ArabicNormalizer.normalizeSectionKey(cleanScope)

            val docRef = db.collection("schedule_timetables").document(safeId)
            val existingSnap = docRef.get().await()
            FirestoreQuotaTracker.recordRead("schedule_timetables", if (existingSnap.exists()) 1L else 0L, existingSnap.metadata.isFromCache)
            val nextVersion = if (existingSnap.exists()) {
                (existingSnap.getLong("version") ?: 1L) + 1L
            } else {
                1L
            }

            if (existingSnap.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "universitySubtitle" to cleanSubtitle,
                    "departmentName" to cleanDept,
                    "academicYear" to cleanYear,
                    "academicSeason" to cleanSeason,
                    "sectionScope" to cleanScope,
                    "sectionKey" to sectionKey,
                    "allowedScopeKeys" to allowedScopeKeys,
                    "entries" to entryMaps,
                    "totalPeriods" to boundedSlots.size,
                    "version" to nextVersion,
                    "published" to published,
                    "updatedBy" to uid,
                    "updatedByName" to cleanUpdater,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!departmentId.isNullOrBlank()) updatePayload["departmentId"] = departmentId
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "universitySubtitle" to cleanSubtitle,
                    "departmentName" to cleanDept,
                    "academicYear" to cleanYear,
                    "academicSeason" to cleanSeason,
                    "sectionScope" to cleanScope,
                    "sectionKey" to sectionKey,
                    "allowedScopeKeys" to allowedScopeKeys,
                    "entries" to entryMaps,
                    "totalPeriods" to boundedSlots.size,
                    "version" to nextVersion,
                    "published" to published,
                    "createdBy" to uid,
                    "updatedBy" to uid,
                    "updatedByName" to cleanUpdater,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!departmentId.isNullOrBlank()) createPayload["departmentId"] = departmentId
                docRef.set(createPayload).await()
            }
            FirestoreQuotaTracker.recordWrite(1L)
            incrementDailyCounter(uid, isAi = false)
            UniCoreCacheManager.invalidateTimetableSnapshots(context)
            governance.logAuditEvent(
                action = "TIMETABLE_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Published cohort timetable '$cleanYear / $cleanDept' (${boundedSlots.size} periods, v$nextVersion)."
            )
            Result.success(
                ScheduleTimetable(
                    id = safeId,
                    title = cleanTitle,
                    universitySubtitle = cleanSubtitle,
                    departmentId = departmentId,
                    departmentName = cleanDept,
                    academicYear = cleanYear,
                    academicSeason = cleanSeason,
                    sectionScope = cleanScope,
                    sectionKey = sectionKey,
                    allowedScopeKeys = allowedScopeKeys,
                    entries = boundedSlots,
                    totalPeriods = boundedSlots.size,
                    version = nextVersion,
                    published = published,
                    createdBy = existingSnap.getString("createdBy").orEmpty().ifBlank { uid },
                    updatedBy = uid,
                    updatedByName = cleanUpdater,
                    isBundledFallback = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScheduleTimetableAsSuperAdmin(
        context: Context,
        timetableId: String,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val safeId = timetableId.trim()
        if (safeId.isBlank()) return Result.failure(UserValidationException("Invalid timetable ID."))
        val docPath = "schedule_timetables/$safeId"
        return try {
            db.collection("schedule_timetables").document(safeId).delete().await()
            FirestoreQuotaTracker.recordWrite(1L)
            UniCoreCacheManager.invalidateTimetableSnapshots(context)
            governance.logAuditEvent(
                action = "TIMETABLE_DELETED",
                severity = AuditSeverity.WARN,
                targetPath = docPath,
                details = "Deleted cohort timetable '$safeId'."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Smart Dynamic 20s One-Time QR Attendance (30s token TTL + 8s grace) ---

    fun observeAttendanceSessions(isStaff: Boolean, studentYear: String = ""): Flow<List<AttendanceSession>> = flow {
        val uid = requireUserId()
        val path = "attendance_sessions"
        val cleanYear = studentYear.trim()
        val cacheKey = "att_sessions_${uid}_${isStaff}_$cleanYear"
        val query = when {
            isStaff -> db.collection(path).limit(100)
            cleanYear.isNotBlank() -> db.collection(path).whereIn("academicYear", listOf("ALL", cleanYear)).limit(100)
            else -> db.collection(path).whereEqualTo("academicYear", "ALL").limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    val list = snap.toObjects(AttendanceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.startedAtMillis }
                    putCachedTtlList(cacheKey, list)
                    list
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun fetchAttendanceSessionsCached(isStaff: Boolean, studentYear: String = ""): Flow<List<AttendanceSession>> = flow {
        val uid = requireUserId()
        val path = "attendance_sessions"
        val cleanYear = studentYear.trim()
        val cacheKey = "att_sessions_${uid}_${isStaff}_$cleanYear"
        getCachedTtlList<AttendanceSession>(cacheKey)?.let { cached ->
            emit(cached)
            return@flow
        }
        val query = when {
            isStaff -> db.collection(path).limit(100)
            cleanYear.isNotBlank() -> db.collection(path).whereIn("academicYear", listOf("ALL", cleanYear)).limit(100)
            else -> db.collection(path).whereEqualTo("academicYear", "ALL").limit(100)
        }
        try {
            val snap = query.get().await()
            FirestoreQuotaTracker.recordRead(path, snap.size().toLong(), snap.metadata.isFromCache)
            val list = snap.toObjects(AttendanceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.startedAtMillis }
            putCachedTtlList(cacheKey, list)
            emit(list)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            unwrapAndLog(error, OperationType.LIST, path, uid)
            throw error
        }
    }

    fun observeAttendanceRecordsForSession(sessionId: String): Flow<List<AttendanceRecord>> = flow {
        val uid = requireUserId()
        if (sessionId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "attendance_sessions/$sessionId/records"
        emitAll(
            db.collection("attendance_sessions").document(sessionId).collection("records")
                .limit(150)
                .snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot("attendance_records", snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.checkInMillis }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllAttendanceRecords(isStaff: Boolean): Flow<List<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val path = "records"
        val cacheKey = "att_records_${uid}_$isStaff"
        val query = if (isStaff) {
            db.collectionGroup(path).limit(100)
        } else {
            db.collectionGroup(path).whereEqualTo("userId", uid).limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot("attendance_records", snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    val list = snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.checkInMillis }
                    putCachedTtlList(cacheKey, list)
                    list
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun fetchAllAttendanceRecordsCached(isStaff: Boolean): Flow<List<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val path = "records"
        val cacheKey = "att_records_${uid}_$isStaff"
        getCachedTtlList<AttendanceRecord>(cacheKey)?.let { cached ->
            emit(cached)
            return@flow
        }
        val query = if (isStaff) {
            db.collectionGroup(path).limit(100)
        } else {
            db.collectionGroup(path).whereEqualTo("userId", uid).limit(100)
        }
        try {
            val snap = query.get().await()
            FirestoreQuotaTracker.recordRead("attendance_records", snap.size().toLong(), snap.metadata.isFromCache)
            val list = snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.checkInMillis }
            putCachedTtlList(cacheKey, list)
            emit(list)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            unwrapAndLog(error, OperationType.LIST, path, uid)
            throw error
        }
    }

    private fun generateQrToken(): String =
        "uc_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    suspend fun startAttendanceSession(
        courseId: String?,
        courseName: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        hostEmail: String?,
        lectureId: String? = null,
        scheduleItemId: String? = null,
        governance: UniCoreGovernanceRepository
    ): Result<AttendanceSession> {
        var docPath = "attendance_sessions"
        return try {
            val uid = requireUserId()
            val cleanCourseName = when (val r = InputValidator.validateBoundedText(courseName, "Course name", 1, 120)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val safeCourseId = courseId?.trim()?.takeIf {
                it.isNotBlank() && InputValidator.validateId(it) is InputValidator.ValidationResult.Valid
            } ?: "general_course"
            val hostName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Lecturer")
                .take(60).ifBlank { "Lecturer" }.let { if (it.length < 2) "Lecturer" else it }
            val safeYear = sanitizeYearOrAll(academicYear)
            val safeSection = sectionName?.let { InputValidator.sanitizeText(it).take(40) }?.takeIf { it.isNotBlank() } ?: "ALL"
            val nowMs = FirestoreQuotaTracker.estimatedServerNowMillis()
            val dateKey = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(nowMs))
            val token = generateQrToken()
            val expiresAt = nowMs + 30_000L

            val safeSectionKey = ArabicNormalizer.normalizeSectionKey(safeSection)
            val docRef = db.collection("attendance_sessions").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "courseId" to safeCourseId,
                "courseName" to cleanCourseName,
                "hostUid" to uid,
                "hostName" to hostName,
                "academicYear" to safeYear,
                "sectionName" to safeSection,
                "sectionKey" to safeSectionKey,
                "sessionDateKey" to dateKey,
                "startedAtMillis" to nowMs,
                "status" to "active",
                "activeToken" to token,
                "tokenSeq" to 1L,
                "tokenExpiresAtMillis" to expiresAt,
                "attendanceCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!hostEmail.isNullOrBlank()) payload["hostEmail"] = hostEmail.trim().take(120)
            if (!lectureId.isNullOrBlank()) payload["lectureId"] = lectureId
            if (!scheduleItemId.isNullOrBlank()) payload["scheduleItemId"] = scheduleItemId
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)

            docRef.set(payload).await()
            FirestoreQuotaTracker.recordWrite(1L)
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "ATTENDANCE_SESSION_STARTED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Started dynamic QR attendance session for '$cleanCourseName' ($safeYear / $safeSection)."
            )
            Result.success(
                AttendanceSession(
                    id = docRef.id,
                    courseId = safeCourseId,
                    courseName = cleanCourseName,
                    lectureId = lectureId,
                    scheduleItemId = scheduleItemId,
                    departmentId = departmentId,
                    departmentName = departmentName,
                    academicYear = safeYear,
                    sectionName = safeSection,
                    sectionKey = safeSectionKey,
                    sessionDateKey = dateKey,
                    hostUid = uid,
                    hostName = hostName,
                    hostEmail = hostEmail,
                    status = "active",
                    activeToken = token,
                    tokenSeq = 1L,
                    tokenExpiresAtMillis = expiresAt,
                    startedAtMillis = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rotateAttendanceToken(session: AttendanceSession): Result<AttendanceSession> {
        val docPath = "attendance_sessions/${session.id}"
        return try {
            requireUserId()
            val nowMs = FirestoreQuotaTracker.estimatedServerNowMillis()
            val newToken = generateQrToken()
            val newSeq = session.tokenSeq + 1L
            val newExpires = nowMs + 30_000L
            val updates = mutableMapOf<String, Any>(
                "previousToken" to session.activeToken,
                "activeToken" to newToken,
                "tokenSeq" to newSeq,
                "tokenExpiresAtMillis" to newExpires,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("attendance_sessions").document(session.id).update(updates).await()
            FirestoreQuotaTracker.recordWrite(1L)
            Result.success(
                session.copy(
                    previousToken = session.activeToken,
                    activeToken = newToken,
                    tokenSeq = newSeq,
                    tokenExpiresAtMillis = newExpires
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun endAttendanceSession(
        session: AttendanceSession,
        archiveReportName: String,
        attendanceCount: Long,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val docPath = "attendance_sessions/${session.id}"
        return try {
            requireUserId()
            val nowMs = System.currentTimeMillis()
            db.collection("attendance_sessions").document(session.id).update(
                mapOf(
                    "status" to "ended",
                    "endedAtMillis" to nowMs,
                    "archiveReportName" to archiveReportName.take(140),
                    "attendanceCount" to attendanceCount.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            governance.logAuditEvent(
                action = "ATTENDANCE_SESSION_ENDED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Ended QR attendance session '${session.courseName}' ($attendanceCount attendees)."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    @SuppressLint("HardwareIds")
    suspend fun submitQrAttendanceCheckIn(
        context: Context,
        rawQrPayload: String,
        studentProfile: UserProfile,
        governance: UniCoreGovernanceRepository
    ): Result<AttendanceRecord> {
        val parsed = ArabicNormalizer.parseQrAttendancePayload(rawQrPayload)
            ?: return Result.failure(UserValidationException("رمز QR غير صالح أو لا يخص نظام حضور UniCore."))
        val uid = requireUserId()
        val studentCode = studentProfile.studentCode?.trim().orEmpty()
        if (studentCode.length < 2) {
            return Result.failure(UserValidationException("يجب توثيق كود الطالب الجامعي أولاً من شاشة البيانات الدراسية."))
        }
        val docPath = "attendance_sessions/${parsed.sessionId}/records/$uid"
        return try {
            val sessionRef = db.collection("attendance_sessions").document(parsed.sessionId)
            val sessionSnap = sessionRef.get(Source.SERVER).await()
            FirestoreQuotaTracker.recordRead("attendance_sessions", 1L, sessionSnap.metadata.isFromCache)
            if (!sessionSnap.exists()) {
                return Result.failure(UserValidationException("جلسة الحضور غير موجودة أو تم حذفها."))
            }
            val session = sessionSnap.toObject(AttendanceSession::class.java)
                ?: return Result.failure(UserValidationException("تعذر قراءة بيانات جلسة الحضور."))
            if (session.status != "active") {
                return Result.failure(UserValidationException("تم إغلاق جلسة الحضور من قِبل المحاضر."))
            }
            if (!ArabicNormalizer.sectionsMatch(studentProfile.sectionName, session.sectionName)) {
                return Result.failure(
                    UserValidationException(
                        "هذه الجلسة مخصصة لسكشن (${session.sectionName}) فقط ولا يمكنك تسجيل الحضور في سكشن غير سكشنك."
                    )
                )
            }
            val nowMs = FirestoreQuotaTracker.estimatedServerNowMillis()
            val tokenMatched = parsed.token == session.activeToken ||
                (!session.previousToken.isNullOrBlank() && parsed.token == session.previousToken)
            if (!tokenMatched || nowMs > session.tokenExpiresAtMillis + 8_000L) {
                return Result.failure(UserValidationException("انتهت صلاحية رمز QR المتجدد. امسح الرمز الحالي المعروض على الشاشة."))
            }
            val recordRef = sessionRef.collection("records").document(uid)
            val existingRecord = runCatching { recordRef.get(Source.SERVER).await() }.getOrNull()
            if (existingRecord != null) {
                FirestoreQuotaTracker.recordRead("attendance_records", 1L, existingRecord.metadata.isFromCache)
            }
            if (existingRecord != null && existingRecord.exists()) {
                return Result.failure(UserValidationException("تم تسجيل حضورك بالفعل في هذه الجلسة."))
            }

            val androidId = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: uid
            val deviceHash = ArabicNormalizer.sha256Hex("${androidId}|${session.id}").take(64)
            val deviceRef = sessionRef.collection("devices").document(deviceHash)

            val cleanName = InputValidator.sanitizeText(studentProfile.displayName).take(80).ifBlank { "Student" }
            val cleanDept = studentProfile.departmentName?.let { InputValidator.sanitizeText(it).take(80) }
            val cleanYear = studentProfile.academicYear?.takeIf { it.isNotBlank() } ?: session.academicYear
            val cleanSection = studentProfile.sectionName?.takeIf { it.isNotBlank() } ?: session.sectionName
            val cleanSectionKey = ArabicNormalizer.normalizeSectionKey(cleanSection)

            val batch = db.batch()
            batch.set(
                deviceRef,
                mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val recordPayload = mutableMapOf<String, Any>(
                "sessionId" to session.id,
                "courseId" to session.courseId.ifBlank { "general_course" },
                "courseName" to session.courseName.take(120),
                "userId" to uid,
                "studentCode" to studentCode,
                "studentName" to cleanName,
                "academicYear" to cleanYear.take(40),
                "sectionName" to cleanSection.take(40),
                "sectionKey" to cleanSectionKey,
                "checkInMillis" to nowMs,
                "status" to "PRESENT",
                "scannedToken" to parsed.token,
                "deviceId" to deviceHash,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!cleanDept.isNullOrBlank()) recordPayload["departmentName"] = cleanDept
            batch.set(recordRef, recordPayload)
            batch.commit().await()
            FirestoreQuotaTracker.recordWrite(2L)

            runCatching { touchStudentLastActive(uid) }
            Result.success(
                AttendanceRecord(
                    id = uid,
                    sessionId = session.id,
                    courseId = session.courseId,
                    courseName = session.courseName,
                    userId = uid,
                    studentName = cleanName,
                    studentCode = studentCode,
                    departmentName = cleanDept,
                    academicYear = cleanYear,
                    sectionName = cleanSection,
                    sectionKey = cleanSectionKey,
                    checkInMillis = nowMs,
                    status = "PRESENT"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Result.failure(UserValidationException("تعذر التسجيل: ربما تم استخدام هذا الجهاز لحساب آخر أو انتهى وقت الرمز."))
            } else {
                handleFirestoreError(e, OperationType.CREATE, docPath)
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertManualAttendanceRecord(
        session: AttendanceSession,
        targetStudent: UserProfile?,
        rawStudentCode: String,
        rawStudentName: String,
        status: String
    ): Result<Unit> {
        val code = ArabicNormalizer.normalizeStudentCode(targetStudent?.studentCode ?: rawStudentCode)
        if (code.length < 2) {
            return Result.failure(UserValidationException("أدخل كود الطالب الصحيح."))
        }
        val cleanName = InputValidator.sanitizeText(targetStudent?.displayName ?: rawStudentName).take(80)
        if (cleanName.length < 2) {
            return Result.failure(UserValidationException("أدخل اسم الطالب."))
        }
        val safeStatus = status.trim().uppercase(Locale.US).takeIf { it in setOf("PRESENT", "LATE", "EXCUSED") } ?: "PRESENT"
        val targetDocId = targetStudent?.userId?.takeIf { it.isNotBlank() } ?: "manual_$code"
        val docPath = "attendance_sessions/${session.id}/records/$targetDocId"
        return try {
            val actorUid = requireUserId()
            val nowMs = System.currentTimeMillis()
            val recRef = db.collection("attendance_sessions").document(session.id).collection("records").document(targetDocId)
            val recSection = (targetStudent?.sectionName?.takeIf { it.isNotBlank() } ?: session.sectionName).take(40)
            val payload = mutableMapOf<String, Any>(
                "sessionId" to session.id,
                "courseId" to session.courseId.ifBlank { "general_course" },
                "courseName" to session.courseName.take(120),
                "userId" to targetDocId,
                "studentCode" to code,
                "studentName" to cleanName,
                "academicYear" to (targetStudent?.academicYear?.takeIf { it.isNotBlank() } ?: session.academicYear).take(40),
                "sectionName" to recSection,
                "sectionKey" to ArabicNormalizer.normalizeSectionKey(recSection),
                "checkInMillis" to nowMs,
                "status" to safeStatus,
                "recordedByUid" to actorUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val dept = targetStudent?.departmentName ?: session.departmentName
            if (!dept.isNullOrBlank()) payload["departmentName"] = dept.take(80)
            recRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendanceSessionAsSuperAdmin(
        sessionId: String,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val cleanId = when (val r = InputValidator.validateId(sessionId)) {
            is InputValidator.ValidationResult.Valid -> r.value
            is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
        }
        val docPath = "attendance_sessions/$cleanId"
        return try {
            requireUserId()
            val sessionRef = db.collection("attendance_sessions").document(cleanId)
            val recordsSnap = runCatching { sessionRef.collection("records").get(Source.SERVER).await() }
                .getOrElse { sessionRef.collection("records").get().await() }
            val devicesSnap = runCatching { sessionRef.collection("devices").get(Source.SERVER).await() }
                .getOrElse { sessionRef.collection("devices").get().await() }

            val allRefs = recordsSnap.documents.map { it.reference } + devicesSnap.documents.map { it.reference }
            allRefs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            sessionRef.delete().await()
            governance.logAuditEvent(
                action = "ATTENDANCE_SESSION_DELETED",
                severity = AuditSeverity.HIGH,
                targetPath = docPath,
                details = "Super Admin deleted QR attendance session and ${recordsSnap.size()} attendance records."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScheduleItem(itemId: String): Result<Unit> {
        val docPath = "schedule_items/$itemId"
        return try {
            requireUserId()
            db.collection("schedule_items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Embedded Live Lecture Rooms (Jitsi Meet Only) ---

    fun observeLectures(isStaff: Boolean, studentYear: String = ""): Flow<List<Lecture>> = flow {
        val uid = requireUserId()
        val path = "lectures"
        val cleanYear = studentYear.trim()
        val query = when {
            isStaff -> db.collection(path).limit(100)
            cleanYear.isNotBlank() -> db.collection(path).whereIn("year", listOf("ALL", cleanYear)).limit(100)
            else -> db.collection(path).whereEqualTo("year", "ALL").limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(Lecture::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { isStaff || it.published }
                        .sortedWith(
                            compareByDescending<Lecture> { it.lectureStatus == LectureStatus.LIVE }
                                .thenBy { it.scheduledAt }
                        )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeLectureAttendances(isStaff: Boolean): Flow<List<LectureAttendance>> = flow {
        val uid = requireUserId()
        val path = "attendance"
        val query = if (isStaff) {
            db.collectionGroup(path).limit(100)
        } else {
            db.collectionGroup(path).whereEqualTo("userId", uid).limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot("lecture_attendance", snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(LectureAttendance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.joinedAtMillis }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createLecture(
        title: String,
        courseName: String,
        courseId: String?,
        doctorId: String?,
        doctorName: String?,
        departmentId: String?,
        departmentName: String?,
        year: String?,
        section: String?,
        scheduledAtMillis: Long,
        durationMinutes: Int,
        goLiveNow: Boolean = false,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "lectures"
        return try {
            val uid = requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Lecture title", 2, 120)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanCourseName = when (val r = InputValidator.validateBoundedText(courseName, "Course name", 1, 120)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val safeDoctorId = doctorId?.trim()?.takeIf { it.isNotBlank() } ?: uid
            val safeDoctorName = InputValidator.sanitizeText(
                doctorName?.takeIf { it.isNotBlank() } ?: auth.currentUser?.displayName ?: "Lecturer"
            ).take(60).ifBlank { "Lecturer" }.let { if (it.length < 2) "Doctor" else it }
            val safeYear = sanitizeYearOrAll(year)
            val safeSection = section?.let { InputValidator.sanitizeText(it).take(40) }?.takeIf { it.isNotBlank() } ?: "ALL"
            val docRef = db.collection("lectures").document()
            docPath = docRef.path
            val roomName = generateSafeJitsiRoomName(docRef.id)
            val statusStr = if (goLiveNow) LectureStatus.LIVE.raw else LectureStatus.SCHEDULED.raw

            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "courseName" to cleanCourseName,
                "doctorId" to safeDoctorId,
                "doctorName" to safeDoctorName,
                "year" to safeYear,
                "academicYear" to safeYear,
                "section" to safeSection,
                "sectionName" to safeSection,
                "sectionKey" to ArabicNormalizer.normalizeSectionKey(safeSection),
                "scheduledAt" to scheduledAtMillis.coerceAtLeast(0L),
                "durationMinutes" to durationMinutes.coerceIn(5, 360).toLong(),
                "status" to statusStr,
                "roomName" to roomName,
                "published" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!courseId.isNullOrBlank()) payload["courseId"] = courseId
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)

            docRef.set(payload).await()
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "LECTURE_CREATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Created embedded Jitsi lecture '$cleanTitle' ($statusStr)."
            )
            governance.sendNotification(
                title = cleanTitle,
                body = if (goLiveNow) {
                    "$safeDoctorName started LIVE lecture: $cleanCourseName. Tap to join inside UniCore."
                } else {
                    "Scheduled live lecture ($cleanCourseName) by $safeDoctorName."
                },
                category = NotificationCategory.LECTURE,
                targetUid = "ALL",
                targetDepartmentId = departmentId,
                targetDepartmentName = departmentName,
                targetYear = safeYear,
                targetSection = safeSection,
                targetRoute = "LIVE_LECTURES",
                targetEntityId = docRef.id,
                courseId = courseId,
                isUrgent = goLiveNow,
                urgentType = if (goLiveNow) "LIVE_STARTED" else null
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun generateSafeJitsiRoomName(seed: String = ""): String {
        val randomChunk = UUID.randomUUID().toString().replace("-", "").take(12).lowercase(Locale.ROOT)
        val timeChunk = System.currentTimeMillis().toString(36).lowercase(Locale.ROOT)
        val safeSeed = seed.replace(Regex("[^a-zA-Z0-9]"), "").take(8).lowercase(Locale.ROOT)
        return listOf("unicore", safeSeed, randomChunk, timeChunk)
            .filter { it.isNotBlank() }
            .joinToString("-")
            .take(64)
    }

    suspend fun updateLectureStatus(
        lecture: Lecture,
        newStatus: LectureStatus,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val docPath = "lectures/${lecture.id}"
        return try {
            requireUserId()
            val needsFreshRoom = newStatus == LectureStatus.LIVE && (
                lecture.lectureStatus == LectureStatus.ENDED ||
                    !lecture.roomName.matches(Regex("^[a-zA-Z0-9\\-]{8,100}$"))
                )
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.raw,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (needsFreshRoom) {
                updates["roomName"] = generateSafeJitsiRoomName(lecture.id)
            }
            db.collection("lectures").document(lecture.id).update(updates).await()
            governance.logAuditEvent(
                action = "LECTURE_STATUS_CHANGED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Lecture '${lecture.title}' status updated to ${newStatus.raw}."
            )
            if (newStatus == LectureStatus.LIVE) {
                governance.sendNotification(
                    title = lecture.title,
                    body = "${lecture.courseName} — Live lecture started by ${lecture.doctorName}! Join now.",
                    category = NotificationCategory.LECTURE,
                    targetUid = "ALL",
                    targetDepartmentId = lecture.departmentId,
                    targetDepartmentName = lecture.departmentName,
                    targetYear = lecture.effectiveYear,
                    targetSection = lecture.effectiveSection,
                    targetRoute = "LIVE_LECTURES",
                    targetEntityId = lecture.id,
                    courseId = lecture.courseId,
                    isUrgent = true,
                    urgentType = "LIVE_STARTED"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun regenerateLectureRoom(
        lecture: Lecture,
        governance: UniCoreGovernanceRepository
    ): Result<String> {
        val docPath = "lectures/${lecture.id}"
        return try {
            requireUserId()
            val newRoom = generateSafeJitsiRoomName(lecture.id)
            db.collection("lectures").document(lecture.id).update(
                mapOf(
                    "roomName" to newRoom,
                    "status" to LectureStatus.LIVE.raw,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            governance.logAuditEvent(
                action = "LECTURE_ROOM_RESTARTED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Restarted Jitsi room for '${lecture.title}' ($newRoom)."
            )
            Result.success(newRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordLectureAttendance(
        lecture: Lecture,
        currentWatched: List<String>
    ): Result<Unit> {
        var docPath = "lectures/${lecture.id}/attendance"
        return try {
            val uid = requireUserId()
            docPath = "lectures/${lecture.id}/attendance/$uid"
            val studentName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Learner")
                .take(60).ifBlank { "Learner" }.let { if (it.length < 2) "Learner" else it }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "lectureId" to lecture.id,
                "studentName" to studentName,
                "joinedAtMillis" to System.currentTimeMillis()
            )
            if (!lecture.courseId.isNullOrBlank()) payload["courseId"] = lecture.courseId
            if (lecture.courseName.isNotBlank()) payload["courseName"] = lecture.courseName.take(120)
            if (lecture.doctorId.isNotBlank()) payload["doctorId"] = lecture.doctorId
            if (lecture.effectiveYear.isNotBlank()) payload["year"] = lecture.effectiveYear.take(40)
            if (lecture.effectiveSection.isNotBlank()) {
                val cleanSec = lecture.effectiveSection.take(40)
                payload["section"] = cleanSec
                payload["sectionKey"] = ArabicNormalizer.normalizeSectionKey(cleanSec)
            }

            db.collection("lectures").document(lecture.id)
                .collection("attendance").document(uid)
                .set(payload)
                .await()
            val trackedCourseKey = lecture.courseId?.takeIf { it.isNotBlank() } ?: lecture.id
            runCatching { markLectureWatchedIfNeeded(trackedCourseKey, currentWatched) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteLecture(lectureId: String): Result<Unit> {
        val docPath = "lectures/$lectureId"
        return try {
            requireUserId()
            db.collection("lectures").document(lectureId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- General / Year / Section Instructions ("تعليمات للكل") ---

    fun observeInstructions(isAdmin: Boolean, studentYear: String = ""): Flow<List<InstructionNotice>> = flow {
        val uid = requireUserId()
        val path = "instructions"
        val cleanYear = studentYear.trim()
        val query = when {
            isAdmin -> db.collection(path).limit(80)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(80)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(80)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(InstructionNotice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<InstructionNotice> { it.priority == InstructionPriority.PINNED.name }
                                .thenByDescending { it.priority == InstructionPriority.IMPORTANT.name }
                                .thenByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createInstruction(
        title: String,
        body: String,
        priority: InstructionPriority,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "instructions"
        return try {
            val uid = requireUserId()
            val cleanTitle = when (val r = InputValidator.validateBoundedText(title, "Instruction title", 2, 120)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanBody = when (val r = InputValidator.validateBoundedText(body, "Instruction body", 2, 1200)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val authorName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Administration")
                .take(60).ifBlank { "Administration" }.let { if (it.length < 2) "Admin" else it }

            val docRef = db.collection("instructions").document()
            docPath = docRef.path
            val safeYear = sanitizeYearOrAll(academicYear)
            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "body" to cleanBody,
                "priority" to priority.name,
                "academicYear" to safeYear,
                "published" to true,
                "createdBy" to uid,
                "createdByName" to authorName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (!departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(departmentName).take(80)
            if (!sectionName.isNullOrBlank()) payload["sectionName"] = InputValidator.sanitizeText(sectionName).take(40)

            docRef.set(payload).await()
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "INSTRUCTION_PUBLISHED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Published instruction '$cleanTitle' (${priority.name})."
            )
            governance.sendNotification(
                title = cleanTitle,
                body = cleanBody.take(200),
                category = NotificationCategory.ANNOUNCEMENT,
                targetUid = "ALL",
                targetDepartmentId = departmentId,
                targetDepartmentName = departmentName,
                targetYear = safeYear,
                targetSection = sectionName
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInstruction(instructionId: String): Result<Unit> {
        val docPath = "instructions/$instructionId"
        return try {
            requireUserId()
            db.collection("instructions").document(instructionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Section Messages ("رسائل وتنبيهات كل سكشن") ---

    fun observeSectionMessages(
        isAdmin: Boolean = false,
        studentYear: String = "",
        studentSection: String = "",
        studentSectionKey: String = ""
    ): Flow<List<SectionMessage>> = flow {
        val uid = requireUserId()
        val path = "section_messages"
        val cleanYear = studentYear.trim()
        val cleanSection = studentSection.trim()
        val cleanSectionKey = studentSectionKey.trim()
        if (!isAdmin && (cleanYear.isBlank() || (cleanSection.isBlank() && cleanSectionKey.isBlank()))) {
            emit(emptyList())
            return@flow
        }
        val query = when {
            isAdmin -> db.collection(path).limit(100)
            cleanSectionKey.isNotBlank() && cleanSectionKey != "ALL" ->
                db.collection(path)
                    .whereEqualTo("academicYear", cleanYear)
                    .whereEqualTo("sectionKey", cleanSectionKey)
                    .limit(100)
            else ->
                db.collection(path)
                    .whereEqualTo("academicYear", cleanYear)
                    .whereEqualTo("sectionName", cleanSection)
                    .limit(100)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(SectionMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<SectionMessage> { it.pinned }
                                .thenByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun sendSectionMessage(
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String,
        senderRole: UserRole,
        messageType: SectionMessageType,
        pinned: Boolean,
        rawText: String,
        videoUrl: String? = null,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "section_messages"
        return try {
            val uid = requireUserId()
            val cleanDept = when (val r = InputValidator.validateBoundedText(departmentName, "Department", 1, 80)) {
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
            val cleanSecKey = ArabicNormalizer.normalizeSectionKey(cleanSec)
            if (senderRole == UserRole.STUDENT && (cleanSecKey == "ALL" || cleanSecKey.isBlank())) {
                return Result.failure(UserValidationException("Section assignment required to post in section chat."))
            }
            val cleanText = when (val r = InputValidator.validateBoundedText(rawText, "Section message", 1, 1000)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanVideo = when (val r = InputValidator.validateOptionalHttpsUrl(videoUrl)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val senderName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "UniCore Member")
                .take(60).ifBlank { "Member" }.let { if (it.length < 2) "Member" else it }

            val safeType = if (senderRole == UserRole.STUDENT) SectionMessageType.MESSAGE else messageType
            val safePinned = if (senderRole == UserRole.STUDENT) false else pinned

            val docRef = db.collection("section_messages").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "departmentName" to cleanDept,
                "academicYear" to cleanYear,
                "sectionName" to cleanSec,
                "sectionKey" to cleanSecKey,
                "senderUid" to uid,
                "senderName" to senderName,
                "senderRole" to senderRole.name,
                "messageType" to safeType.name,
                "isPinned" to safePinned,
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!departmentId.isNullOrBlank()) payload["departmentId"] = departmentId
            if (cleanVideo != null) payload["videoUrl"] = cleanVideo

            docRef.set(payload).await()
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "SECTION_MESSAGE_SENT",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Posted ${safeType.name} in $cleanDept / $cleanYear / $cleanSec."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSectionMessage(
        messageId: String,
        governance: UniCoreGovernanceRepository? = null
    ): Result<Unit> {
        val docPath = "section_messages/$messageId"
        return try {
            requireUserId()
            db.collection("section_messages").document(messageId).delete().await()
            governance?.logAuditEvent(
                action = "SECTION_MESSAGE_DELETED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Deleted section message."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementDailyCounter(userId: String, isAi: Boolean): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user quota update." }
            val field = if (isAi) "aiCallsToday" else "writesToday"
            db.collection("users").document(userId).update(
                mapOf(
                    field to FieldValue.increment(1L),
                    "quotaDayKey" to ZeroCostQuotaManager.currentUtcDayKey(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            FirestoreQuotaTracker.recordWrite(1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun forceRefreshServerCache(isStaff: Boolean, studentYear: String): Result<Unit> {
        clearHomeSummaryCache()
        return try {
            val uid = requireUserId()
            val cleanYear = studentYear.trim()
            var totalReads = 0L
            coroutineScope {
                val docTasks = listOf(
                    async { db.collection("system_settings").document("global").get(Source.SERVER).await() }
                )
                val queryTasks = mutableListOf(
                    async { db.collection("departments").limit(50).get(Source.SERVER).await() },
                    async { db.collection("academic_sections").limit(80).get(Source.SERVER).await() }
                )
                if (isStaff) {
                    queryTasks.add(async { db.collection("courses").limit(150).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("schedule_items").limit(150).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("lectures").limit(100).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("quizzes").limit(100).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("attendance_sessions").limit(100).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("instructions").limit(80).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("drive_folders").limit(100).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("challenge_questions").limit(150).get(Source.SERVER).await() })
                    queryTasks.add(async { db.collection("leaderboard_entries").limit(150).get(Source.SERVER).await() })
                } else if (cleanYear.isNotBlank()) {
                    queryTasks.add(async {
                        db.collection("courses").whereEqualTo("published", true)
                            .whereIn("academicYear", listOf("ALL", cleanYear)).limit(150).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("schedule_items").whereEqualTo("published", true)
                            .whereIn("academicYear", listOf("ALL", cleanYear)).limit(150).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("lectures").whereIn("year", listOf("ALL", cleanYear)).limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("quizzes").whereEqualTo("published", true)
                            .whereIn("academicYear", listOf("ALL", cleanYear)).limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("attendance_sessions").whereIn("academicYear", listOf("ALL", cleanYear)).limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("instructions").whereEqualTo("published", true)
                            .whereIn("academicYear", listOf("ALL", cleanYear)).limit(80).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("drive_folders").whereIn("academicYear", listOf("ALL", cleanYear)).limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("challenge_questions").whereEqualTo("published", true)
                            .whereIn("academicYear", listOf("ALL", cleanYear)).limit(150).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("leaderboard_entries").whereEqualTo("academicYear", cleanYear)
                            .limit(100).get(Source.SERVER).await()
                    })
                } else {
                    queryTasks.add(async {
                        db.collection("courses").whereEqualTo("published", true)
                            .whereEqualTo("academicYear", "ALL").limit(150).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("schedule_items").whereEqualTo("published", true)
                            .whereEqualTo("academicYear", "ALL").limit(150).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("lectures").whereEqualTo("year", "ALL").limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("quizzes").whereEqualTo("published", true)
                            .whereEqualTo("academicYear", "ALL").limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("attendance_sessions").whereEqualTo("academicYear", "ALL").limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("instructions").whereEqualTo("published", true)
                            .whereEqualTo("academicYear", "ALL").limit(80).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("drive_folders").whereEqualTo("academicYear", "ALL").limit(100).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("challenge_questions").whereEqualTo("published", true)
                            .whereEqualTo("academicYear", "ALL").limit(150).get(Source.SERVER).await()
                    })
                    queryTasks.add(async {
                        db.collection("leaderboard_entries").whereEqualTo("userId", uid)
                            .limit(10).get(Source.SERVER).await()
                    })
                }
                docTasks.forEach { d ->
                    val snap = d.await()
                    if (snap.exists()) totalReads += 1L
                }
                queryTasks.forEach { q ->
                    val snap = q.await()
                    totalReads += snap.size().toLong()
                }
            }
            if (totalReads > 0L) {
                FirestoreQuotaTracker.recordRead("force_refresh", totalReads, false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Curriculum Challenge Question Bank ("بنك أسئلة التحديات") ---

    fun observeChallengeQuestions(isStaff: Boolean, studentYear: String = ""): Flow<List<ChallengeQuestion>> = flow {
        val uid = requireUserId()
        val path = "challenge_questions"
        val cleanYear = studentYear.trim()
        val query = when {
            isStaff -> db.collection(path).limit(150)
            cleanYear.isNotBlank() -> db.collection(path)
                .whereEqualTo("published", true)
                .whereIn("academicYear", listOf("ALL", cleanYear))
                .limit(150)
            else -> db.collection(path)
                .whereEqualTo("published", true)
                .whereEqualTo("academicYear", "ALL")
                .limit(150)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(ChallengeQuestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveChallengeQuestion(
        course: Course,
        questionText: String,
        options: List<String>,
        correctIdx: Int,
        explanation: String,
        sourceType: String = "MANUAL",
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        var docPath = "challenge_questions"
        return try {
            val uid = requireUserId()
            val cleanQ = when (val r = InputValidator.validateBoundedText(questionText, "Question", 5, 400)) {
                is InputValidator.ValidationResult.Valid -> r.value
                is InputValidator.ValidationResult.Invalid -> return Result.failure(UserValidationException(r.reason))
            }
            val cleanOpts = options.map { InputValidator.sanitizeText(it).take(180) }.filter { it.isNotBlank() }.take(4)
            if (cleanOpts.size < 2) {
                return Result.failure(UserValidationException("At least 2 options are required."))
            }
            val safeCorrect = correctIdx.coerceIn(0, cleanOpts.lastIndex)
            val cleanExp = InputValidator.sanitizeText(explanation).take(400).ifBlank { cleanOpts[safeCorrect] }
                .let { if (it.length < 2) "Answer: ${cleanOpts[safeCorrect]}".take(400) else it }
            val cleanCourseTitle = InputValidator.sanitizeText(course.title).take(120)
                .ifBlank { "Course" }.let { if (it.length < 2) "Course" else it }
            val creatorName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Instructor")
                .take(60).ifBlank { "Instructor" }.let { if (it.length < 2) "Dr" else it }

            val docRef = db.collection("challenge_questions").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "courseId" to course.id,
                "courseTitle" to cleanCourseTitle,
                "academicYear" to sanitizeYearOrAll(course.academicYear),
                "question" to cleanQ,
                "options" to cleanOpts,
                "correctIdx" to safeCorrect,
                "explanation" to cleanExp,
                "sourceType" to if (sourceType == "AI_GENERATED") "AI_GENERATED" else "MANUAL",
                "published" to true,
                "createdBy" to uid,
                "createdByName" to creatorName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!course.departmentId.isNullOrBlank()) payload["departmentId"] = course.departmentId
            if (!course.departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(course.departmentName).take(80)
            if (!course.sectionName.isNullOrBlank()) {
                val cleanSec = InputValidator.sanitizeText(course.sectionName).take(40)
                payload["sectionName"] = cleanSec
                payload["sectionKey"] = ArabicNormalizer.normalizeSectionKey(cleanSec)
            }

            docRef.set(payload).await()
            incrementDailyCounter(uid, isAi = false)
            governance.logAuditEvent(
                action = "CHALLENGE_QUESTION_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Added ${payload["sourceType"]} question for $cleanCourseTitle."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveBulkChallengeQuestions(
        course: Course,
        drafts: List<AiTutorRepository.GeneratedChallengeDraft>,
        governance: UniCoreGovernanceRepository
    ): Result<Int> {
        if (drafts.isEmpty()) return Result.success(0)
        return try {
            val uid = requireUserId()
            val cleanCourseTitle = InputValidator.sanitizeText(course.title).take(120)
                .ifBlank { "Course" }.let { if (it.length < 2) "Course" else it }
            val creatorName = InputValidator.sanitizeText(auth.currentUser?.displayName ?: "Instructor")
                .take(60).ifBlank { "Instructor" }.let { if (it.length < 2) "Dr" else it }
            val batch = db.batch()
            var saved = 0
            drafts.take(10).forEach { draft ->
                val cleanQ = InputValidator.sanitizeText(draft.question).take(400)
                val cleanOpts = draft.options.map { InputValidator.sanitizeText(it).take(180) }.filter { it.isNotBlank() }.take(4)
                if (cleanQ.length < 5 || cleanOpts.size < 2) return@forEach
                val safeCorrect = draft.correctIdx.coerceIn(0, cleanOpts.lastIndex)
                val cleanExp = InputValidator.sanitizeText(draft.explanation).take(400)
                    .ifBlank { cleanOpts[safeCorrect] }
                    .let { if (it.length < 2) "Answer: ${cleanOpts[safeCorrect]}".take(400) else it }
                val docRef = db.collection("challenge_questions").document()
                val payload = mutableMapOf<String, Any>(
                    "courseId" to course.id,
                    "courseTitle" to cleanCourseTitle,
                    "academicYear" to sanitizeYearOrAll(course.academicYear),
                    "question" to cleanQ,
                    "options" to cleanOpts,
                    "correctIdx" to safeCorrect,
                    "explanation" to cleanExp,
                    "sourceType" to "AI_GENERATED",
                    "published" to true,
                    "createdBy" to uid,
                    "createdByName" to creatorName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!course.departmentId.isNullOrBlank()) payload["departmentId"] = course.departmentId
                if (!course.departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(course.departmentName).take(80)
                if (!course.sectionName.isNullOrBlank()) {
                    val cleanSec = InputValidator.sanitizeText(course.sectionName).take(40)
                    payload["sectionName"] = cleanSec
                    payload["sectionKey"] = ArabicNormalizer.normalizeSectionKey(cleanSec)
                }
                batch.set(docRef, payload)
                saved++
            }
            if (saved > 0) {
                batch.commit().await()
                incrementDailyCounter(uid, isAi = false)
                governance.logAuditEvent(
                    action = "CHALLENGE_QUESTION_UPDATED",
                    severity = AuditSeverity.INFO,
                    targetPath = "challenge_questions",
                    details = "Saved $saved AI-generated challenge questions for $cleanCourseTitle."
                )
            }
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "challenge_questions")
            Result.failure(e)
        }
    }

    suspend fun deleteChallengeQuestion(
        questionId: String,
        governance: UniCoreGovernanceRepository
    ): Result<Unit> {
        val docPath = "challenge_questions/$questionId"
        return try {
            requireUserId()
            db.collection("challenge_questions").document(questionId).delete().await()
            governance.logAuditEvent(
                action = "CHALLENGE_QUESTION_UPDATED",
                severity = AuditSeverity.INFO,
                targetPath = docPath,
                details = "Deleted curriculum challenge question."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Challenge XP & Streak Leaderboard ---

    fun observeLeaderboardEntries(isStaff: Boolean = false, studentYear: String = ""): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard_entries"
        val cleanYear = studentYear.trim()
        val query: Query = when {
            isStaff -> db.collection(path).limit(150)
            cleanYear.isNotBlank() -> db.collection(path).whereEqualTo("academicYear", cleanYear).limit(100)
            else -> db.collection(path).whereEqualTo("userId", uid).limit(10)
        }
        emitAll(
            query.snapshots()
                .onStart { FirestoreQuotaTracker.recordListenerOpened() }
                .onCompletion { FirestoreQuotaTracker.recordListenerClosed() }
                .map { snap ->
                    FirestoreQuotaTracker.recordSnapshot(path, snap.size(), countBillableChanges(snap), snap.metadata.isFromCache)
                    snap.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun syncMyLeaderboardEntry(
        userProfile: UserProfile,
        totalXp: Int,
        streakCount: Int,
        roundsCompleted: Int,
        lastRoundId: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (userProfile.userId.isNotBlank() && userProfile.userId != uid) return Result.success(Unit)
        val docRef = db.collection("leaderboard_entries").document(uid)
        return try {
            val existingSnap = runCatching { docRef.get().await() }.getOrNull()
            if (existingSnap != null) {
                FirestoreQuotaTracker.recordRead("leaderboard_entries", 1L, existingSnap.metadata.isFromCache)
            }
            val cleanName = InputValidator.sanitizeText(
                userProfile.displayName.ifBlank { auth.currentUser?.displayName ?: "UniCore Student" }
            ).take(60).ifBlank { "Student" }.let { if (it.length < 2) "Student" else it }
            val normalizedRole = UserRole.fromRaw(userProfile.role).name
            if (normalizedRole != UserRole.STUDENT.name) return Result.success(Unit)
            val serverNowMs = FirestoreQuotaTracker.estimatedServerNowMillis()
            val maxRoundBound = (serverNowMs / 43_200_000L) + 1L
            val safeLastRoundArg = lastRoundId.coerceIn(-1L, maxRoundBound)

            if (existingSnap == null || !existingSnap.exists()) {
                val safeInitXp = totalXp.coerceIn(0, 75)
                val safeInitStreak = streakCount.coerceIn(0, 4)
                val safeInitRounds = roundsCompleted.coerceIn(0, 1)
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "role" to UserRole.STUDENT.name,
                    "totalXp" to safeInitXp,
                    "streakCount" to safeInitStreak,
                    "roundsCompleted" to safeInitRounds,
                    "lastRoundId" to safeLastRoundArg,
                    "updatedAtMillis" to serverNowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!userProfile.departmentId.isNullOrBlank()) payload["departmentId"] = userProfile.departmentId
                if (!userProfile.departmentName.isNullOrBlank()) payload["departmentName"] = InputValidator.sanitizeText(userProfile.departmentName).take(80)
                if (!userProfile.academicYear.isNullOrBlank()) payload["academicYear"] = InputValidator.sanitizeText(userProfile.academicYear).take(40)
                if (!userProfile.sectionName.isNullOrBlank()) {
                    val cleanSec = InputValidator.sanitizeText(userProfile.sectionName).take(40)
                    payload["sectionName"] = cleanSec
                    payload["sectionKey"] = userProfile.sectionKey?.takeIf { it.isNotBlank() }
                        ?: ArabicNormalizer.normalizeSectionKey(cleanSec)
                }
                docRef.set(payload).await()
                FirestoreQuotaTracker.recordWrite(1L)
            } else {
                val prevXp = (existingSnap.getLong("totalXp") ?: 0L).toInt().coerceAtLeast(0)
                val prevStreak = (existingSnap.getLong("streakCount") ?: 0L).toInt().coerceAtLeast(0)
                val prevRounds = (existingSnap.getLong("roundsCompleted") ?: 0L).toInt().coerceAtLeast(0)
                val prevLastRound = existingSnap.getLong("lastRoundId") ?: -1L
                val prevUpdatedAtMillis = existingSnap.getLong("updatedAtMillis") ?: 0L
                val prevName = existingSnap.getString("displayName").orEmpty()
                val prevYear = existingSnap.getString("academicYear").orEmpty()
                val prevSecKey = existingSnap.getString("sectionKey").orEmpty()

                val nextRoundId = maxOf(safeLastRoundArg, prevLastRound).coerceAtMost(maxRoundBound)
                val canAdvanceRound = prevRounds == 0 || nextRoundId > prevLastRound
                val nextRounds = if (canAdvanceRound) {
                    roundsCompleted.coerceIn(prevRounds, prevRounds + 1)
                } else {
                    prevRounds
                }
                val maxDelta = if (nextRounds > prevRounds) 40 else 15
                val roundXpCeiling = (nextRounds + 1) * 185
                val nextXp = totalXp.coerceIn(prevXp, minOf(prevXp + maxDelta, roundXpCeiling).coerceAtLeast(prevXp))
                val roundStreakCeiling = (nextRounds + 1) * 10
                val nextStreak = if (streakCount <= 0) {
                    0
                } else {
                    streakCount.coerceAtMost(minOf(prevStreak + 1, roundStreakCeiling))
                }
                val nextUpdatedAtMillis = maxOf(serverNowMs, prevUpdatedAtMillis)
                val targetYear = userProfile.academicYear?.trim().orEmpty()
                val targetSec = userProfile.sectionName?.trim().orEmpty()
                val targetSecKey = userProfile.sectionKey?.takeIf { it.isNotBlank() }
                    ?: if (targetSec.isNotBlank()) ArabicNormalizer.normalizeSectionKey(targetSec) else ""

                val changed = nextXp != prevXp ||
                    nextStreak != prevStreak ||
                    nextRounds != prevRounds ||
                    nextRoundId != prevLastRound ||
                    cleanName != prevName ||
                    targetYear != prevYear ||
                    targetSecKey != prevSecKey

                if (changed) {
                    val patch = mutableMapOf<String, Any>(
                        "displayName" to cleanName,
                        "totalXp" to nextXp,
                        "streakCount" to nextStreak,
                        "roundsCompleted" to nextRounds,
                        "lastRoundId" to nextRoundId,
                        "updatedAtMillis" to nextUpdatedAtMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!userProfile.departmentId.isNullOrBlank()) patch["departmentId"] = userProfile.departmentId
                    if (!userProfile.departmentName.isNullOrBlank()) patch["departmentName"] = InputValidator.sanitizeText(userProfile.departmentName).take(80)
                    if (targetYear.isNotBlank()) patch["academicYear"] = InputValidator.sanitizeText(targetYear).take(40)
                    if (targetSec.isNotBlank()) {
                        patch["sectionName"] = InputValidator.sanitizeText(targetSec).take(40)
                        patch["sectionKey"] = targetSecKey
                    }
                    docRef.update(patch).await()
                    FirestoreQuotaTracker.recordWrite(1L)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "leaderboard_entries/$uid")
            Result.failure(e)
        }
    }

    internal fun unwrapAndLog(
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

    suspend fun runSuperAdminSecurityDiagnostics(context: Context): List<com.example.security.SecurityProbeItem> {
        val uid = requireUserId()
        val projectId = com.google.firebase.FirebaseApp.getInstance().options.projectId
            ?: "gen-lang-client-0870704520"
        val databaseId = CoreRuntimeConfig.firestoreDatabaseId
        return com.example.security.SuperAdminDiagnosticsEngine.runSecurityProbes(
            db = db,
            projectId = projectId,
            databaseId = databaseId,
            currentUid = uid
        )
    }

    suspend fun runJitsiAndQrDiagnostics(
        configuredPrimary: String,
        configuredFallback: String
    ): com.example.security.JitsiQrDiagnosticReport {
        requireUserId()
        return com.example.security.SuperAdminDiagnosticsEngine.probeJitsiPoolAndClock(
            configuredPrimary = configuredPrimary,
            configuredFallback = configuredFallback,
            probeClockOffset = { probeServerClockOffset() }
        )
    }
}
