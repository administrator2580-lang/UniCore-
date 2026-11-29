package com.example.data.repository

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.util.Calendar
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class GoogleClassroomTask(
    val externalId: String,
    val title: String,
    val description: String,
    val courseTitle: String,
    val dueAtMillis: Long,
    val classroomLink: String?
)

sealed interface ClassroomAuthOutcome {
    data class Authorized(val accessToken: String) : ClassroomAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : ClassroomAuthOutcome
    data class Failed(val message: String) : ClassroomAuthOutcome
}

object GoogleClassroomSyncHelper {
    private val classroomScopes = listOf(
        Scope("https://www.googleapis.com/auth/classroom.courses.readonly"),
        Scope("https://www.googleapis.com/auth/classroom.coursework.me.readonly")
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder().build()
    }

    suspend fun requestAuthorization(activity: Activity): ClassroomAuthOutcome =
        suspendCancellableCoroutine { cont ->
            try {
                val request = AuthorizationRequest.builder()
                    .setRequestedScopes(classroomScopes)
                    .build()
                Identity.getAuthorizationClient(activity)
                    .authorize(request)
                    .addOnSuccessListener { result ->
                        if (!cont.isActive) return@addOnSuccessListener
                        val pendingIntent = result.pendingIntent
                        val token = result.accessToken
                        when {
                            result.hasResolution() && pendingIntent != null -> {
                                cont.resume(ClassroomAuthOutcome.NeedsResolution(pendingIntent))
                            }
                            !token.isNullOrBlank() -> {
                                cont.resume(ClassroomAuthOutcome.Authorized(token))
                            }
                            else -> {
                                cont.resume(
                                    ClassroomAuthOutcome.Failed(
                                        "Unable to obtain Google Classroom access token."
                                    )
                                )
                            }
                        }
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) {
                            cont.resume(
                                ClassroomAuthOutcome.Failed(
                                    err.localizedMessage ?: "Google Classroom authorization failed."
                                )
                            )
                        }
                    }
            } catch (err: Throwable) {
                if (cont.isActive) {
                    cont.resume(
                        ClassroomAuthOutcome.Failed(
                            err.localizedMessage ?: "Google Classroom authorization unavailable."
                        )
                    )
                }
            }
        }

    fun extractAccessTokenFromIntent(context: Context, data: Intent?): String? {
        if (data == null) return null
        return runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
                .accessToken
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    suspend fun fetchActiveCoursework(accessToken: String): Result<List<GoogleClassroomTask>> =
        withContext(Dispatchers.IO) {
            try {
                val coursesJson = getJson(
                    url = "https://classroom.googleapis.com/v1/courses?courseStates=ACTIVE&pageSize=12",
                    accessToken = accessToken
                )
                val coursesArray = coursesJson.optJSONArray("courses")
                    ?: return@withContext Result.success(emptyList())

                val nowMillis = System.currentTimeMillis()
                val cutoffMillis = nowMillis - 14L * 24L * 60L * 60L * 1000L
                val collected = mutableListOf<GoogleClassroomTask>()

                for (i in 0 until coursesArray.length().coerceAtMost(12)) {
                    val courseObj = coursesArray.optJSONObject(i) ?: continue
                    val courseId = courseObj.optString("id").trim()
                    if (courseId.isBlank()) continue
                    val courseName = courseObj.optString("name").trim().ifBlank { "Google Classroom" }

                    val cwJson = runCatching {
                        getJson(
                            url = "https://classroom.googleapis.com/v1/courses/$courseId/courseWork?pageSize=20",
                            accessToken = accessToken
                        )
                    }.getOrNull() ?: continue

                    val workArray = cwJson.optJSONArray("courseWork") ?: continue
                    for (j in 0 until workArray.length()) {
                        val cw = workArray.optJSONObject(j) ?: continue
                        val cwId = cw.optString("id").trim()
                        val title = cw.optString("title").trim()
                        if (cwId.isBlank() || title.isBlank()) continue

                        val dueMs = parseClassroomDueMillis(
                            dueDateObj = cw.optJSONObject("dueDate"),
                            dueTimeObj = cw.optJSONObject("dueTime")
                        )
                        if (dueMs > 0L && dueMs < cutoffMillis) continue

                        val description = cw.optString("description").trim()
                            .ifBlank { "Imported from Google Classroom ($courseName)" }
                        val altLink = cw.optString("alternateLink").trim()
                            .takeIf { it.startsWith("https://") }

                        collected.add(
                            GoogleClassroomTask(
                                externalId = cwId,
                                title = title.take(120),
                                description = description.take(800),
                                courseTitle = courseName.take(100),
                                dueAtMillis = dueMs,
                                classroomLink = altLink
                            )
                        )
                    }
                }

                val sorted = collected
                    .sortedBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
                    .take(25)
                Result.success(sorted)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun getJson(url: String, accessToken: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Google Classroom API returned ${response.code}: $rawBody")
            }
            return if (rawBody.isBlank()) JSONObject() else JSONObject(rawBody)
        }
    }

    private fun parseClassroomDueMillis(dueDateObj: JSONObject?, dueTimeObj: JSONObject?): Long {
        if (dueDateObj == null) return 0L
        val year = dueDateObj.optInt("year", 0)
        val month = dueDateObj.optInt("month", 0)
        val day = dueDateObj.optInt("day", 0)
        if (year <= 0 || month <= 0 || day <= 0) return 0L

        val hours = dueTimeObj?.optInt("hours", 23) ?: 23
        val minutes = dueTimeObj?.optInt("minutes", 59) ?: 59
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, (month - 1).coerceIn(0, 11), day, hours.coerceIn(0, 23), minutes.coerceIn(0, 59), 0)
        }.timeInMillis
    }
}
