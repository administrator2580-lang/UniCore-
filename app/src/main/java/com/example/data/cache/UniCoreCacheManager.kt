package com.example.data.cache

import android.content.Context
import android.util.LruCache
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.ScheduleTimetable
import com.example.data.model.SystemSettings
import com.example.data.model.TimetableSlot
import com.example.security.FirestoreQuotaTracker
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object UniCoreCacheManager {

    private const val FIRESTORE_CACHE_SIZE_BYTES = 100L * 1024L * 1024L // 100 MB persistent local cache
    private const val COURSE_CACHE_MAX_BYTES = 80L * 1024L * 1024L // 80 MB LRU disk cap
    private const val QUIZ_IMAGE_CACHE_MAX_BYTES = 25L * 1024L * 1024L // 25 MB LRU disk cap
    private const val SETTINGS_TTL_MILLIS = 15L * 60L * 1000L // 15 minutes
    const val TIMETABLE_TTL_MILLIS = 60L * 60L * 1000L // 60 minutes (cohort schedule cache)
    private const val QUIZ_IMAGE_TTL_MILLIS = 24L * 60L * 60L * 1000L // 24 hours
    private const val FILE_CACHE_MAX_AGE_MILLIS = 7L * 24L * 60L * 60L * 1000L // 7 days
    private const val SETTINGS_PREFS = "unicore_settings_snapshot_v1"
    private const val KEY_SETTINGS_JSON = "global_settings_json"
    private const val KEY_SETTINGS_SAVED_AT = "global_settings_saved_at"
    private const val KEY_DEPARTMENTS_JSON = "departments_snapshot_json"
    private const val KEY_DEPARTMENTS_SAVED_AT = "departments_snapshot_saved_at"
    private const val KEY_SECTIONS_JSON = "sections_snapshot_json"
    private const val KEY_SECTIONS_SAVED_AT = "sections_snapshot_saved_at"
    private const val TIMETABLE_KEY_PREFIX = "timetable_snapshot_v1_"

    private val configuredInstances = ConcurrentHashMap.newKeySet<Int>()

    // Bounded 8 MB in-memory LRU for recently viewed quiz images
    private val quizMemoryCache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    /**
     * Configures Firestore with explicit 100 MB persistent local disk cache + local index manager
     * safely and idempotently before reads/listeners begin.
     */
    fun configureFirestore(db: FirebaseFirestore) {
        val identity = System.identityHashCode(db)
        if (!configuredInstances.add(identity)) return
        runCatching {
            val persistentSettings = PersistentCacheSettings.newBuilder()
                .setSizeBytes(FIRESTORE_CACHE_SIZE_BYTES)
                .build()
            val settings = FirebaseFirestoreSettings.Builder(db.firestoreSettings)
                .setLocalCacheSettings(persistentSettings)
                .build()
            db.firestoreSettings = settings
        }
        runCatching {
            db.persistentCacheIndexManager?.enableIndexAutoCreation()
        }
    }

    fun courseCacheDir(context: Context): File =
        File(context.applicationContext.filesDir, "course_cache").apply { mkdirs() }

    fun quizImageCacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, "quiz_image_cache").apply { mkdirs() }

    /**
     * Deletes superseded cached files for a courseId (keepFileName preserved) and enforces LRU size cap.
     */
    fun evictSupersededCourseFiles(context: Context, courseId: String, keepFileName: String? = null) {
        if (courseId.isBlank()) return
        runCatching {
            val dir = courseCacheDir(context)
            val prefix = "course_${courseId}_"
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(prefix) && file.name != keepFileName) {
                    file.delete()
                }
            }
            pruneDirectoryLru(dir, COURSE_CACHE_MAX_BYTES, excludePrefix = "gdrive_")
        }
    }

    fun invalidateCourseCache(context: Context, courseId: String) {
        evictSupersededCourseFiles(context, courseId, keepFileName = null)
    }

    fun pruneCourseCacheLru(context: Context) {
        runCatching {
            pruneDirectoryLru(courseCacheDir(context), COURSE_CACHE_MAX_BYTES, excludePrefix = "gdrive_")
        }
    }

    suspend fun getCachedQuizImage(
        context: Context,
        quizId: String,
        versionTag: String
    ): ByteArray? {
        if (quizId.isBlank()) return null
        val cacheKey = "${quizId}_$versionTag"
        quizMemoryCache.get(cacheKey)?.let {
            FirestoreQuotaTracker.recordCacheHit()
            return it
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val dir = quizImageCacheDir(context)
                val file = File(dir, "quiz_${cacheKey}.img")
                if (!file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) return@runCatching null
                if (file.exists() && file.length() > 0L) {
                    val age = System.currentTimeMillis() - file.lastModified()
                    if (age > QUIZ_IMAGE_TTL_MILLIS) {
                        file.delete()
                        return@runCatching null
                    }
                    file.setLastModified(System.currentTimeMillis())
                    val bytes = file.readBytes()
                    quizMemoryCache.put(cacheKey, bytes)
                    FirestoreQuotaTracker.recordCacheHit()
                    bytes
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    suspend fun putCachedQuizImage(
        context: Context,
        quizId: String,
        versionTag: String,
        bytes: ByteArray
    ) {
        if (quizId.isBlank() || bytes.isEmpty()) return
        val cacheKey = "${quizId}_$versionTag"
        quizMemoryCache.put(cacheKey, bytes)
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = quizImageCacheDir(context)
                val targetName = "quiz_${cacheKey}.img"
                // Delete older cached images for the same quizId so edited quiz images never stale
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && f.name.startsWith("quiz_${quizId}_") && f.name != targetName) {
                        f.delete()
                    }
                }
                val file = File(dir, targetName)
                if (file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                    val tmp = File(dir, "$targetName.tmp")
                    tmp.writeBytes(bytes)
                    if (file.exists()) file.delete()
                    tmp.renameTo(file)
                }
                pruneDirectoryLru(dir, QUIZ_IMAGE_CACHE_MAX_BYTES)
            }
        }
    }

    fun invalidateQuizImage(context: Context, quizId: String) {
        if (quizId.isBlank()) return
        runCatching {
            val snapshot = quizMemoryCache.snapshot()
            snapshot.keys.filter { it.startsWith("${quizId}_") }.forEach { quizMemoryCache.remove(it) }
            quizImageCacheDir(context).listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("quiz_${quizId}_")) {
                    f.delete()
                }
            }
        }
    }

    fun clearTransientCaches(context: Context) {
        runCatching {
            quizMemoryCache.evictAll()
            quizImageCacheDir(context).listFiles()?.forEach { it.delete() }
            File(context.applicationContext.filesDir, "drive_index.json").delete()
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    fun saveSystemSettingsSnapshot(context: Context, settings: SystemSettings) {
        runCatching {
            val obj = JSONObject().apply {
                put("dailyAiLimitPerUser", settings.dailyAiLimitPerUser)
                put("dailyWriteLimitPerUser", settings.dailyWriteLimitPerUser)
                put("maxFileUploadBytes", settings.maxFileUploadBytes)
                put("aiEnabled", settings.aiEnabled)
                put("zeroCostLockActive", settings.zeroCostLockActive)
                put("tutorialVideoUrl", settings.tutorialVideoUrl ?: "")
                put("tutorialVideoTitle", settings.tutorialVideoTitle ?: "")
                put("pomodoroFocusMinutes", settings.pomodoroFocusMinutes)
                put("pomodoroBreakMinutes", settings.pomodoroBreakMinutes)
                put("footerDevelopedBy", settings.footerDevelopedBy ?: "")
                put("footerPoweredBy", settings.footerPoweredBy ?: "")
                put("footerDirectedBy", settings.footerDirectedBy ?: "")
                put("creditsTypewriterEnabled", settings.creditsTypewriterEnabled)
                put("creditsPlacements", JSONArray(settings.creditsPlacements))
                put("scheduleImportUrl", settings.scheduleImportUrl ?: "")
                put("showAttendanceInProgress", settings.showAttendanceInProgress)
                put("progressAttendanceWeight", settings.progressAttendanceWeight)
                put("jitsiDomain", settings.jitsiDomain)
                put("jitsiFallbackDomain", settings.jitsiFallbackDomain)
            }
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SETTINGS_JSON, obj.toString())
                .putLong(KEY_SETTINGS_SAVED_AT, System.currentTimeMillis())
                .apply()
        }
    }

    fun loadSystemSettingsSnapshot(context: Context): SystemSettings? {
        return runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            val savedAt = prefs.getLong(KEY_SETTINGS_SAVED_AT, 0L)
            if (savedAt > 0L && (System.currentTimeMillis() - savedAt) > SETTINGS_TTL_MILLIS) {
                prefs.edit().remove(KEY_SETTINGS_JSON).remove(KEY_SETTINGS_SAVED_AT).apply()
                return null
            }
            val raw = prefs.getString(KEY_SETTINGS_JSON, null)
                ?: return null
            val obj = JSONObject(raw)
            val placements = mutableListOf<String>()
            val arr = obj.optJSONArray("creditsPlacements")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i)?.takeIf { it.isNotBlank() }?.let { placements.add(it) }
                }
            }
            FirestoreQuotaTracker.recordCacheHit()
            SystemSettings(
                id = "global",
                dailyAiLimitPerUser = obj.optLong("dailyAiLimitPerUser", 20L),
                dailyWriteLimitPerUser = obj.optLong("dailyWriteLimitPerUser", 100L),
                maxFileUploadBytes = obj.optLong("maxFileUploadBytes", 5_242_880L),
                aiEnabled = obj.optBoolean("aiEnabled", true),
                zeroCostLockActive = obj.optBoolean("zeroCostLockActive", false),
                tutorialVideoUrl = obj.optString("tutorialVideoUrl").takeIf { it.isNotBlank() },
                tutorialVideoTitle = obj.optString("tutorialVideoTitle").takeIf { it.isNotBlank() },
                pomodoroFocusMinutes = obj.optLong("pomodoroFocusMinutes", 25L),
                pomodoroBreakMinutes = obj.optLong("pomodoroBreakMinutes", 5L),
                footerDevelopedBy = obj.optString("footerDevelopedBy").takeIf { it.isNotBlank() },
                footerPoweredBy = obj.optString("footerPoweredBy").takeIf { it.isNotBlank() },
                footerDirectedBy = obj.optString("footerDirectedBy").takeIf { it.isNotBlank() },
                creditsTypewriterEnabled = obj.optBoolean("creditsTypewriterEnabled", true),
                creditsPlacements = if (placements.isEmpty()) listOf("ALL") else placements,
                scheduleImportUrl = obj.optString("scheduleImportUrl").takeIf { it.isNotBlank() },
                showAttendanceInProgress = obj.optBoolean("showAttendanceInProgress", true),
                progressAttendanceWeight = obj.optLong("progressAttendanceWeight", 25L),
                jitsiDomain = obj.optString("jitsiDomain").ifBlank { "meet.jit.si" },
                jitsiFallbackDomain = obj.optString("jitsiFallbackDomain").ifBlank { "meet.ffmuc.net" }
            )
        }.getOrNull()
    }

    fun invalidateSystemSettingsSnapshot(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_SETTINGS_JSON)
                .remove(KEY_SETTINGS_SAVED_AT)
                .apply()
        }
    }

    fun saveDepartmentsSnapshot(context: Context, list: List<AcademicDepartment>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { dept ->
                arr.put(
                    JSONObject().apply {
                        put("id", dept.id)
                        put("name", dept.name)
                        put("years", JSONArray(dept.years))
                        put("createdBy", dept.createdBy)
                    }
                )
            }
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DEPARTMENTS_JSON, arr.toString())
                .putLong(KEY_DEPARTMENTS_SAVED_AT, System.currentTimeMillis())
                .apply()
        }
    }

    fun loadDepartmentsSnapshot(context: Context): List<AcademicDepartment>? {
        return runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            val savedAt = prefs.getLong(KEY_DEPARTMENTS_SAVED_AT, 0L)
            if (savedAt <= 0L || (System.currentTimeMillis() - savedAt) > SETTINGS_TTL_MILLIS) {
                prefs.edit().remove(KEY_DEPARTMENTS_JSON).remove(KEY_DEPARTMENTS_SAVED_AT).apply()
                return null
            }
            val raw = prefs.getString(KEY_DEPARTMENTS_JSON, null) ?: return null
            val arr = JSONArray(raw)
            val result = mutableListOf<AcademicDepartment>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val yearsArr = obj.optJSONArray("years")
                val years = mutableListOf<String>()
                if (yearsArr != null) {
                    for (j in 0 until yearsArr.length()) {
                        yearsArr.optString(j)?.takeIf { it.isNotBlank() }?.let { years.add(it) }
                    }
                }
                result.add(
                    AcademicDepartment(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        years = years,
                        createdBy = obj.optString("createdBy")
                    )
                )
            }
            FirestoreQuotaTracker.recordCacheHit(1L)
            result
        }.getOrNull()
    }

    fun invalidateDepartmentsSnapshot(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_DEPARTMENTS_JSON)
                .remove(KEY_DEPARTMENTS_SAVED_AT)
                .apply()
        }
    }

    fun saveAcademicSectionsSnapshot(context: Context, list: List<AcademicSection>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { sec ->
                arr.put(
                    JSONObject().apply {
                        put("id", sec.id)
                        put("name", sec.name)
                        put("sectionKey", sec.sectionKey)
                        put("departmentId", sec.departmentId ?: "")
                        put("departmentName", sec.departmentName ?: "")
                        put("academicYear", sec.academicYear ?: "")
                        put("orderIndex", sec.orderIndex)
                        put("createdBy", sec.createdBy)
                        put("updatedBy", sec.updatedBy)
                    }
                )
            }
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SECTIONS_JSON, arr.toString())
                .putLong(KEY_SECTIONS_SAVED_AT, System.currentTimeMillis())
                .apply()
        }
    }

    fun loadAcademicSectionsSnapshot(context: Context): List<AcademicSection>? {
        return runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .let { it }
            val savedAt = prefs.getLong(KEY_SECTIONS_SAVED_AT, 0L)
            if (savedAt <= 0L || (System.currentTimeMillis() - savedAt) > SETTINGS_TTL_MILLIS) {
                prefs.edit().remove(KEY_SECTIONS_JSON).remove(KEY_SECTIONS_SAVED_AT).apply()
                return null
            }
            val raw = prefs.getString(KEY_SECTIONS_JSON, null) ?: return null
            val arr = JSONArray(raw)
            val result = mutableListOf<AcademicSection>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                result.add(
                    AcademicSection(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        sectionKey = obj.optString("sectionKey"),
                        departmentId = obj.optString("departmentId").takeIf { it.isNotBlank() },
                        departmentName = obj.optString("departmentName").takeIf { it.isNotBlank() },
                        academicYear = obj.optString("academicYear").takeIf { it.isNotBlank() },
                        orderIndex = obj.optLong("orderIndex", 0L),
                        createdBy = obj.optString("createdBy"),
                        updatedBy = obj.optString("updatedBy")
                    )
                )
            }
            FirestoreQuotaTracker.recordCacheHit(1L)
            result
        }.getOrNull()
    }

    fun invalidateAcademicSectionsSnapshot(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_SECTIONS_JSON)
                .remove(KEY_SECTIONS_SAVED_AT)
                .apply()
        }
    }

    data class TimetableCacheResult(
        val bundles: List<ScheduleTimetable>,
        val cachedAtMillis: Long
    )

    fun saveTimetableSnapshot(
        context: Context,
        scopeKey: String,
        bundles: List<ScheduleTimetable>,
        savedAtMillis: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val arr = JSONArray()
            bundles.forEach { tt ->
                val entriesArr = JSONArray()
                tt.entries.forEach { slot ->
                    entriesArr.put(
                        JSONObject().apply {
                            put("academicYear", slot.academicYear)
                            put("departmentName", slot.departmentName)
                            put("sectionScope", slot.sectionScope)
                            put("sectionKey", slot.sectionKey)
                            put("dayOfWeek", slot.dayOfWeek)
                            put("dayName", slot.dayName)
                            put("slotType", slot.slotType)
                            put("subject", slot.subject)
                            put("instructorName", slot.instructorName)
                            put("roomOrLab", slot.roomOrLab)
                            put("startTimeText", slot.startTimeText)
                            put("endTimeText", slot.endTimeText)
                            put("orderIndex", slot.orderIndex)
                        }
                    )
                }
                arr.put(
                    JSONObject().apply {
                        put("id", tt.id)
                        put("title", tt.title)
                        put("universitySubtitle", tt.universitySubtitle)
                        put("departmentId", tt.departmentId ?: "")
                        put("departmentName", tt.departmentName)
                        put("academicYear", tt.academicYear)
                        put("academicSeason", tt.academicSeason)
                        put("sectionScope", tt.sectionScope)
                        put("sectionKey", tt.sectionKey)
                        put("allowedScopeKeys", JSONArray(tt.allowedScopeKeys))
                        put("entries", entriesArr)
                        put("totalPeriods", tt.totalPeriods)
                        put("version", tt.version)
                        put("published", tt.published)
                        put("createdBy", tt.createdBy)
                        put("updatedBy", tt.updatedBy)
                        put("updatedByName", tt.updatedByName)
                        put("isBundledFallback", tt.isBundledFallback)
                    }
                )
            }
            val safeKey = scopeKey.replace(Regex("[^A-Za-z0-9_\\u0600-\\u06FF-]"), "_").take(80)
            context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString("${TIMETABLE_KEY_PREFIX}${safeKey}_json", arr.toString())
                .putLong("${TIMETABLE_KEY_PREFIX}${safeKey}_at", savedAtMillis)
                .apply()
        }
    }

    fun loadTimetableSnapshot(context: Context, scopeKey: String): TimetableCacheResult? {
        return runCatching {
            val safeKey = scopeKey.replace(Regex("[^A-Za-z0-9_\\u0600-\\u06FF-]"), "_").take(80)
            val prefs = context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            val savedAt = prefs.getLong("${TIMETABLE_KEY_PREFIX}${safeKey}_at", 0L)
            if (savedAt <= 0L || (System.currentTimeMillis() - savedAt) > TIMETABLE_TTL_MILLIS) {
                prefs.edit()
                    .remove("${TIMETABLE_KEY_PREFIX}${safeKey}_json")
                    .remove("${TIMETABLE_KEY_PREFIX}${safeKey}_at")
                    .apply()
                return null
            }
            val raw = prefs.getString("${TIMETABLE_KEY_PREFIX}${safeKey}_json", null) ?: return null
            val arr = JSONArray(raw)
            val list = mutableListOf<ScheduleTimetable>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val allowedArr = obj.optJSONArray("allowedScopeKeys")
                val allowedKeys = buildList {
                    if (allowedArr != null) {
                        for (k in 0 until allowedArr.length()) {
                            allowedArr.optString(k)?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val entriesArr = obj.optJSONArray("entries")
                val entries = mutableListOf<TimetableSlot>()
                if (entriesArr != null) {
                    for (j in 0 until entriesArr.length()) {
                        val s = entriesArr.optJSONObject(j) ?: continue
                        entries.add(
                            TimetableSlot(
                                academicYear = s.optString("academicYear"),
                                departmentName = s.optString("departmentName"),
                                sectionScope = s.optString("sectionScope", "ALL"),
                                sectionKey = s.optString("sectionKey", "ALL"),
                                dayOfWeek = s.optInt("dayOfWeek", 0),
                                dayName = s.optString("dayName", "Saturday"),
                                slotType = s.optString("slotType", "LECTURE"),
                                subject = s.optString("subject"),
                                instructorName = s.optString("instructorName"),
                                roomOrLab = s.optString("roomOrLab"),
                                startTimeText = s.optString("startTimeText"),
                                endTimeText = s.optString("endTimeText"),
                                orderIndex = s.optInt("orderIndex", j)
                            )
                        )
                    }
                }
                list.add(
                    ScheduleTimetable(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        universitySubtitle = obj.optString("universitySubtitle"),
                        departmentId = obj.optString("departmentId").takeIf { it.isNotBlank() },
                        departmentName = obj.optString("departmentName"),
                        academicYear = obj.optString("academicYear"),
                        academicSeason = obj.optString("academicSeason"),
                        sectionScope = obj.optString("sectionScope", "ALL"),
                        sectionKey = obj.optString("sectionKey", "ALL"),
                        allowedScopeKeys = allowedKeys,
                        entries = entries,
                        totalPeriods = obj.optInt("totalPeriods", entries.size),
                        version = obj.optLong("version", 1L),
                        published = obj.optBoolean("published", true),
                        createdBy = obj.optString("createdBy"),
                        updatedBy = obj.optString("updatedBy"),
                        updatedByName = obj.optString("updatedByName"),
                        isBundledFallback = obj.optBoolean("isBundledFallback", false)
                    )
                )
            }
            FirestoreQuotaTracker.recordCacheHit(1L)
            TimetableCacheResult(bundles = list, cachedAtMillis = savedAt)
        }.getOrNull()
    }

    fun invalidateTimetableSnapshots(context: Context) {
        runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith(TIMETABLE_KEY_PREFIX) }.forEach { editor.remove(it) }
            editor.apply()
        }
    }

    internal fun pruneDirectoryLru(
        dir: File,
        maxBytes: Long,
        excludePrefix: String? = null
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val now = System.currentTimeMillis()
        val candidates = dir.listFiles()
            ?.filter { f ->
                f.isFile &&
                    !f.name.endsWith(".tmp") &&
                    (excludePrefix == null || !f.name.startsWith(excludePrefix))
            }
            ?.filter { f ->
                if (now - f.lastModified() > FILE_CACHE_MAX_AGE_MILLIS) {
                    f.delete()
                    false
                } else {
                    true
                }
            }
            ?.sortedBy { it.lastModified() }
            .orEmpty()
        var total = candidates.sumOf { it.length() }
        for (file in candidates) {
            if (total <= maxBytes) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }
}
