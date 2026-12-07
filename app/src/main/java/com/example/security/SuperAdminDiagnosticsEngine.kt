package com.example.security

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

enum class DiagnosticStatus {
    SECURED,
    VULNERABILITY,
    WARNING
}

data class SecurityProbeItem(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val status: DiagnosticStatus,
    val evidenceAr: String,
    val evidenceEn: String
)

enum class JitsiHostHealth {
    OPEN_READY,
    MODERATOR_REQUIRED,
    DOWN
}

data class JitsiHostProbeItem(
    val host: String,
    val health: JitsiHostHealth,
    val latencyMs: Long,
    val detailAr: String,
    val detailEn: String
)

data class JitsiQrDiagnosticReport(
    val hosts: List<JitsiHostProbeItem>,
    val recommendedPrimary: String,
    val recommendedFallback: String,
    val clockOffsetMs: Long,
    val clockProbeSucceeded: Boolean
)

object SuperAdminDiagnosticsEngine {

    val FREE_COMMUNITY_HOSTS = listOf(
        "meet.ffmuc.net",
        "jitsi.riot.im",
        "framatalk.org",
        "meet.mayfirst.org",
        "meet.jit.si"
    )

    suspend fun runSecurityProbes(
        db: FirebaseFirestore,
        projectId: String,
        databaseId: String,
        currentUid: String
    ): List<SecurityProbeItem> = coroutineScope {
        val restProbeDeferred = async(Dispatchers.IO) { probeUnauthenticatedRestReads(projectId, databaseId) }
        val auditProbeDeferred = async { probeAuditLogImmutability(db) }
        val xpProbeDeferred = async { probeLeaderboardXpBounds(db, projectId, databaseId) }
        val qrProbeDeferred = async { probeQrAttendanceBypass(db, currentUid) }
        val guardrailDeferred = async { evaluateScaleGuardrails() }

        listOf(
            restProbeDeferred.await(),
            auditProbeDeferred.await(),
            xpProbeDeferred.await(),
            qrProbeDeferred.await(),
            guardrailDeferred.await()
        )
    }

    private fun probeUnauthenticatedRestReads(
        projectId: String,
        databaseId: String
    ): SecurityProbeItem {
        val collections = listOf("users", "student_roster", "audit_logs", "attendance_sessions")
        val results = mutableListOf<Pair<String, Int>>()
        var anyLeaked = false
        var networkFailed = false

        for (col in collections) {
            val code = executeRestRequest(
                url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents/$col?pageSize=1",
                method = "GET",
                jsonBody = null
            )
            results += col to code
            if (code == 200) anyLeaked = true
            if (code <= 0) networkFailed = true
        }

        val summary = results.joinToString(", ") { "${it.first}:${it.second}" }
        return when {
            anyLeaked -> SecurityProbeItem(
                id = "rest_unauth_isolation",
                titleAr = "عزل البيانات والسكاشن بدون مصادقة (REST)",
                titleEn = "Unauthenticated Cross-Section & PII Isolation (REST)",
                status = DiagnosticStatus.VULNERABILITY,
                evidenceAr = "تمكن طلب بدون توثيق من القراءة ($summary)",
                evidenceEn = "Unauthenticated GET returned 200 ($summary)"
            )
            networkFailed && results.none { it.second == 401 || it.second == 403 } -> SecurityProbeItem(
                id = "rest_unauth_isolation",
                titleAr = "عزل البيانات والسكاشن بدون مصادقة (REST)",
                titleEn = "Unauthenticated Cross-Section & PII Isolation (REST)",
                status = DiagnosticStatus.WARNING,
                evidenceAr = "تعذر الاتصال بنقطة REST للفحص ($summary)",
                evidenceEn = "Could not reach REST endpoint ($summary)"
            )
            else -> SecurityProbeItem(
                id = "rest_unauth_isolation",
                titleAr = "عزل البيانات والسكاشن بدون مصادقة (REST)",
                titleEn = "Unauthenticated Cross-Section & PII Isolation (REST)",
                status = DiagnosticStatus.SECURED,
                evidenceAr = "تم رفض جميع القراءات غير المصرح بها ($summary)",
                evidenceEn = "All unauthenticated reads denied ($summary)"
            )
        }
    }

    private suspend fun probeAuditLogImmutability(db: FirebaseFirestore): SecurityProbeItem {
        return try {
            db.collection("audit_logs")
                .document("diag_immutable_probe")
                .update(mapOf("details" to "diag_tamper_probe"))
                .await()
            SecurityProbeItem(
                id = "audit_immutable",
                titleAr = "حماية سجل المراقبة (Audit Logs Immutability)",
                titleEn = "Immutable Audit Log Rule Enforcement",
                status = DiagnosticStatus.VULNERABILITY,
                evidenceAr = "تمكن العميل من تعديل سجل المراقبة!",
                evidenceEn = "Client write to audit_logs unexpectedly succeeded!"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                SecurityProbeItem(
                    id = "audit_immutable",
                    titleAr = "حماية سجل المراقبة (Audit Logs Immutability)",
                    titleEn = "Immutable Audit Log Rule Enforcement",
                    status = DiagnosticStatus.SECURED,
                    evidenceAr = "firestore.rules رفض التعديل فوراً (PERMISSION_DENIED)",
                    evidenceEn = "Denied by firestore.rules (PERMISSION_DENIED)"
                )
            } else {
                SecurityProbeItem(
                    id = "audit_immutable",
                    titleAr = "حماية سجل المراقبة (Audit Logs Immutability)",
                    titleEn = "Immutable Audit Log Rule Enforcement",
                    status = DiagnosticStatus.WARNING,
                    evidenceAr = "استجابة غير متوقعة: ${e.code.name}",
                    evidenceEn = "Unexpected Firestore response: ${e.code.name}"
                )
            }
        } catch (e: Exception) {
            SecurityProbeItem(
                id = "audit_immutable",
                titleAr = "حماية سجل المراقبة (Audit Logs Immutability)",
                titleEn = "Immutable Audit Log Rule Enforcement",
                status = DiagnosticStatus.WARNING,
                evidenceAr = e.message ?: "Error",
                evidenceEn = e.message ?: "Error"
            )
        }
    }

    private suspend fun probeLeaderboardXpBounds(
        db: FirebaseFirestore,
        projectId: String,
        databaseId: String
    ): SecurityProbeItem {
        val unauthPatchCode = withContext(Dispatchers.IO) {
            executeRestRequest(
                url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents/leaderboard_entries/diag_xp_probe",
                method = "PATCH",
                jsonBody = """{"fields":{"totalXp":{"integerValue":"9999999"}}}"""
            )
        }
        var unexpectedSdkCode = ""
        val capProbeBlocked = try {
            db.collection("leaderboard_entries")
                .document("diag_cap_probe")
                .set(
                    mapOf(
                        "userId" to "diag_cap_probe",
                        "displayName" to "Diag Probe",
                        "role" to "STUDENT",
                        "totalXp" to 500L,
                        "streakCount" to 99L,
                        "roundsCompleted" to 0L,
                        "lastRoundId" to 1L,
                        "updatedAtMillis" to System.currentTimeMillis(),
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    )
                )
                .await()
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                unexpectedSdkCode = e.code.name
            }
            e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        } catch (e: Exception) {
            unexpectedSdkCode = e.javaClass.simpleName
            false
        }

        val restBlocked = unauthPatchCode == 401 || unauthPatchCode == 403 || unauthPatchCode <= 0
        return when {
            capProbeBlocked && restBlocked -> SecurityProbeItem(
                id = "xp_streak_tamper",
                titleAr = "منع التلاعب بنقاط XP والـ Streak من العميل",
                titleEn = "Client XP / Streak Tamper Resistance",
                status = DiagnosticStatus.SECURED,
                evidenceAr = "رفضت القواعد تضخيم XP/Streak (PERMISSION_DENIED) ورفض REST التعديل ($unauthPatchCode)",
                evidenceEn = "Blocked inflated XP/Streak write (PERMISSION_DENIED) & REST PATCH ($unauthPatchCode)"
            )
            unexpectedSdkCode.isNotBlank() -> SecurityProbeItem(
                id = "xp_streak_tamper",
                titleAr = "منع التلاعب بنقاط XP والـ Streak من العميل",
                titleEn = "Client XP / Streak Tamper Resistance",
                status = DiagnosticStatus.WARNING,
                evidenceAr = "تعذر إتمام الفحص بسبب استجابة: $unexpectedSdkCode (rest=$unauthPatchCode)",
                evidenceEn = "Probe returned non-rule status: $unexpectedSdkCode (rest=$unauthPatchCode)"
            )
            else -> SecurityProbeItem(
                id = "xp_streak_tamper",
                titleAr = "منع التلاعب بنقاط XP والـ Streak من العميل",
                titleEn = "Client XP / Streak Tamper Resistance",
                status = DiagnosticStatus.VULNERABILITY,
                evidenceAr = "لم تُحظر محاولة تجاوز حد النقاط (sdkBlocked=$capProbeBlocked, rest=$unauthPatchCode)",
                evidenceEn = "XP tamper check was not blocked (sdkBlocked=$capProbeBlocked, rest=$unauthPatchCode)"
            )
        }
    }

    private suspend fun probeQrAttendanceBypass(
        db: FirebaseFirestore,
        currentUid: String
    ): SecurityProbeItem {
        return try {
            val nowMs = System.currentTimeMillis()
            db.collection("attendance_sessions")
                .document("diag_fake_session")
                .collection("records")
                .document(currentUid)
                .set(
                    mapOf(
                        "sessionId" to "diag_fake_session",
                        "courseId" to "diag_course_probe",
                        "courseName" to "Diag Probe Course",
                        "userId" to currentUid,
                        "studentCode" to "0000",
                        "studentName" to "Diag Probe",
                        "academicYear" to "Year 1",
                        "sectionName" to "Section 1",
                        "checkInMillis" to nowMs,
                        "status" to "PRESENT",
                        "scannedToken" to "invalid_probe_token",
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    )
                )
                .await()
            SecurityProbeItem(
                id = "qr_spoof_guard",
                titleAr = "حماية حضور الـ QR وتوثيق السكشن/الجلسة",
                titleEn = "QR Check-in Session & Section Rule Validation",
                status = DiagnosticStatus.VULNERABILITY,
                evidenceAr = "نجحت محاولة تسجيل حضور على جلسة وهمية!",
                evidenceEn = "Attendance write against fake session unexpectedly succeeded!"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                SecurityProbeItem(
                    id = "qr_spoof_guard",
                    titleAr = "حماية حضور الـ QR وتوثيق السكشن/الجلسة",
                    titleEn = "QR Check-in Session & Section Rule Validation",
                    status = DiagnosticStatus.SECURED,
                    evidenceAr = "مرفوض: يشترط جلسة نشطة ومطابقة السكشن والكود والتوكن (PERMISSION_DENIED)",
                    evidenceEn = "Denied: requires active session, matching section, code & token (PERMISSION_DENIED)"
                )
            } else {
                SecurityProbeItem(
                    id = "qr_spoof_guard",
                    titleAr = "حماية حضور الـ QR وتوثيق السكشن/الجلسة",
                    titleEn = "QR Check-in Session & Section Rule Validation",
                    status = DiagnosticStatus.WARNING,
                    evidenceAr = "استجابة غير متوقعة: ${e.code.name}",
                    evidenceEn = "Unexpected response: ${e.code.name}"
                )
            }
        } catch (e: Exception) {
            SecurityProbeItem(
                id = "qr_spoof_guard",
                titleAr = "حماية حضور الـ QR وتوثيق السكشن/الجلسة",
                titleEn = "QR Check-in Session & Section Rule Validation",
                status = DiagnosticStatus.WARNING,
                evidenceAr = e.message ?: "Error",
                evidenceEn = e.message ?: "Error"
            )
        }
    }

    private fun evaluateScaleGuardrails(): SecurityProbeItem {
        val stats = FirestoreQuotaTracker.snapshot.value
        val listenersOk = stats.activeListeners <= 12
        val status = if (listenersOk) DiagnosticStatus.SECURED else DiagnosticStatus.WARNING
        return SecurityProbeItem(
            id = "scale_guardrails",
            titleAr = "جاهزية الجلسة لـ 1,000 مستخدم (Listeners + Cache + TTL)",
            titleEn = "1,000-User Scale Guardrails (Bounded Listeners & Cache)",
            status = status,
            evidenceAr = "مستمعون نشطون: ${stats.activeListeners}/12 • ضربات الكاش: ${stats.cacheHits} • نبضات موفّرة: ${stats.skippedHeartbeatWrites}",
            evidenceEn = "Active listeners: ${stats.activeListeners}/12 • Cache hits: ${stats.cacheHits} • Saved heartbeats: ${stats.skippedHeartbeatWrites}"
        )
    }

    suspend fun probeJitsiPoolAndClock(
        configuredPrimary: String,
        configuredFallback: String,
        probeClockOffset: suspend () -> Result<Long>
    ): JitsiQrDiagnosticReport = coroutineScope {
        val hostsToTest = buildList {
            configuredPrimary.trim().lowercase().takeIf { it.isNotBlank() }?.let(::add)
            configuredFallback.trim().lowercase().takeIf { it.isNotBlank() }?.let(::add)
            addAll(FREE_COMMUNITY_HOSTS)
        }.distinct()

        val clockDeferred = async { probeClockOffset() }
        val hostResults = hostsToTest.map { host ->
            async(Dispatchers.IO) { probeSingleJitsiHost(host) }
        }.awaitAll()

        val clockResult = clockDeferred.await()
        val openHosts = hostResults.filter { it.health == JitsiHostHealth.OPEN_READY }.sortedBy { it.latencyMs }
        val fallbackReachable = hostResults.filter { it.health != JitsiHostHealth.DOWN }.sortedBy { it.latencyMs }

        val bestPrimary = openHosts.firstOrNull()?.host
            ?: fallbackReachable.firstOrNull()?.host
            ?: "meet.ffmuc.net"
        val bestFallback = openHosts.drop(1).firstOrNull()?.host
            ?: fallbackReachable.firstOrNull { it.host != bestPrimary }?.host
            ?: "jitsi.riot.im"

        JitsiQrDiagnosticReport(
            hosts = hostResults,
            recommendedPrimary = bestPrimary,
            recommendedFallback = bestFallback,
            clockOffsetMs = FirestoreQuotaTracker.snapshot.value.serverClockOffsetMs,
            clockProbeSucceeded = clockResult.isSuccess
        )
    }

    private fun probeSingleJitsiHost(host: String): JitsiHostProbeItem {
        val startMs = System.currentTimeMillis()
        var configText: String? = null
        var httpCode = -1
        try {
            val conn = (URL("https://$host/config.js").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                useCaches = false
                setRequestProperty("User-Agent", "UniCore-Diagnostics/1.0")
            }
            try {
                httpCode = conn.responseCode
                if (httpCode in 200..399) {
                    configText = conn.inputStream.bufferedReader().use { reader ->
                        val buf = CharArray(8192)
                        val read = reader.read(buf)
                        if (read > 0) String(buf, 0, read) else ""
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            httpCode = -1
        }

        if (httpCode !in 200..399) {
            try {
                val headConn = (URL("https://$host/").openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    useCaches = false
                }
                try {
                    httpCode = headConn.responseCode
                } finally {
                    headConn.disconnect()
                }
            } catch (_: Exception) {
                httpCode = -1
            }
        }

        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (httpCode !in 200..399) {
            return JitsiHostProbeItem(
                host = host,
                health = JitsiHostHealth.DOWN,
                latencyMs = latency,
                detailAr = "تعذر الاتصال (HTTP $httpCode)",
                detailEn = "Unreachable (HTTP $httpCode)"
            )
        }

        val requiresModByConfig = configText?.let { body ->
            val lower = body.lowercase()
            lower.contains("enableuserrolesbasedontoken:true") ||
                lower.contains("enableuserrolesbasedontoken: true") ||
                lower.contains("p2p") && lower.contains("authentication") && !lower.contains("anonymousdomain")
        } ?: false

        val isKnownModWall = host == "meet.jit.si" || host.endsWith(".jit.si") || requiresModByConfig
        return if (isKnownModWall) {
            JitsiHostProbeItem(
                host = host,
                health = JitsiHostHealth.MODERATOR_REQUIRED,
                latencyMs = latency,
                detailAr = "متاح ($latency ms) لكنه يطلب تسجيل مشرف (Moderator)",
                detailEn = "Reachable (${latency}ms) — requires Moderator login"
            )
        } else {
            JitsiHostProbeItem(
                host = host,
                health = JitsiHostHealth.OPEN_READY,
                latencyMs = latency,
                detailAr = "يعمل بشكل ممتاز ومفتوح مجاناً ($latency ms)",
                detailEn = "Healthy open community host (${latency}ms)"
            )
        }
    }

    private fun executeRestRequest(url: String, method: String, jsonBody: String?): Int {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 5_000
                readTimeout = 5_000
                useCaches = false
                if (jsonBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                if (jsonBody != null) {
                    conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                }
                conn.responseCode
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            -1
        }
    }
}
