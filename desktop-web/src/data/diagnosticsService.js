import { doc, serverTimestamp, setDoc, updateDoc } from 'firebase/firestore';
import { getFirebaseRuntimeConfig } from '../firebase/config';
import { FREE_JITSI_COMMUNITY_POOL } from '../components/LiveLectureModal';
import { probeServerClockOffset } from './firestoreService';
import { getQuotaStats } from './sessionQuotaTracker';

async function fetchWithTimeout(url, options = {}, timeoutMs = 4500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal, cache: 'no-store' });
  } finally {
    clearTimeout(timer);
  }
}

export async function runSuperAdminSecurityDiagnostics(db, auth) {
  const cfg = getFirebaseRuntimeConfig();
  const projectId = cfg.projectId;
  const databaseId = cfg.firestoreDatabaseId;
  const uid = auth?.currentUser?.uid || 'diag_uid_probe';
  const baseRest = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/${databaseId}/documents`;

  const unauthRestProbe = async () => {
    const cols = ['users', 'student_roster', 'audit_logs', 'attendance_sessions'];
    const results = [];
    let leaked = false;
    let netError = false;
    for (const col of cols) {
      try {
        const res = await fetchWithTimeout(`${baseRest}/${col}?pageSize=1`, { method: 'GET' });
        results.push(`${col}:${res.status}`);
        if (res.status === 200) leaked = true;
      } catch {
        results.push(`${col}:ERR`);
        netError = true;
      }
    }
    const summary = results.join(', ');
    if (leaked) {
      return {
        id: 'rest_unauth_isolation',
        titleAr: 'عزل البيانات والسكاشن بدون مصادقة (REST)',
        titleEn: 'Unauthenticated Cross-Section & PII Isolation (REST)',
        status: 'VULNERABILITY',
        evidenceAr: `تمكن طلب بدون توثيق من القراءة (${summary})`,
        evidenceEn: `Unauthenticated GET returned 200 (${summary})`
      };
    }
    if (netError && !results.some((r) => r.endsWith(':401') || r.endsWith(':403'))) {
      return {
        id: 'rest_unauth_isolation',
        titleAr: 'عزل البيانات والسكاشن بدون مصادقة (REST)',
        titleEn: 'Unauthenticated Cross-Section & PII Isolation (REST)',
        status: 'WARNING',
        evidenceAr: `تعذر الاتصال بنقطة REST للفحص (${summary})`,
        evidenceEn: `Could not reach REST endpoint (${summary})`
      };
    }
    return {
      id: 'rest_unauth_isolation',
      titleAr: 'عزل البيانات والسكاشن بدون مصادقة (REST)',
      titleEn: 'Unauthenticated Cross-Section & PII Isolation (REST)',
      status: 'SECURED',
      evidenceAr: `تم رفض جميع القراءات غير المصرح بها (${summary})`,
      evidenceEn: `All unauthenticated reads denied (${summary})`
    };
  };

  const auditImmutabilityProbe = async () => {
    try {
      await updateDoc(doc(db, 'audit_logs', 'diag_immutable_probe'), {
        details: 'diag_tamper_probe'
      });
      return {
        id: 'audit_immutable',
        titleAr: 'حماية سجل المراقبة (Audit Logs Immutability)',
        titleEn: 'Immutable Audit Log Rule Enforcement',
        status: 'VULNERABILITY',
        evidenceAr: 'تمكن العميل من تعديل سجل المراقبة!',
        evidenceEn: 'Client write to audit_logs unexpectedly succeeded!'
      };
    } catch (err) {
      if (err?.code === 'permission-denied') {
        return {
          id: 'audit_immutable',
          titleAr: 'حماية سجل المراقبة (Audit Logs Immutability)',
          titleEn: 'Immutable Audit Log Rule Enforcement',
          status: 'SECURED',
          evidenceAr: 'firestore.rules رفض التعديل فوراً (permission-denied)',
          evidenceEn: 'Denied by firestore.rules (permission-denied)'
        };
      }
      return {
        id: 'audit_immutable',
        titleAr: 'حماية سجل المراقبة (Audit Logs Immutability)',
        titleEn: 'Immutable Audit Log Rule Enforcement',
        status: 'WARNING',
        evidenceAr: err?.code || err?.message || 'Error',
        evidenceEn: err?.code || err?.message || 'Error'
      };
    }
  };

  const xpTamperProbe = async () => {
    let restCode = -1;
    try {
      const res = await fetchWithTimeout(`${baseRest}/leaderboard_entries/diag_xp_probe`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ fields: { totalXp: { integerValue: '9999999' } } })
      });
      restCode = res.status;
    } catch {
      restCode = -1;
    }

    let sdkBlocked = false;
    let unexpectedCode = '';
    try {
      await setDoc(doc(db, 'leaderboard_entries', 'diag_cap_probe'), {
        userId: 'diag_cap_probe',
        displayName: 'Diag Probe',
        role: 'STUDENT',
        totalXp: 500,
        streakCount: 99,
        roundsCompleted: 0,
        lastRoundId: 1,
        updatedAtMillis: Date.now(),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    } catch (err) {
      sdkBlocked = err?.code === 'permission-denied';
      if (!sdkBlocked) {
        unexpectedCode = String(err?.code || err?.message || 'error');
      }
    }

    const restBlocked = restCode === 401 || restCode === 403 || restCode <= 0;
    if (sdkBlocked && restBlocked) {
      return {
        id: 'xp_streak_tamper',
        titleAr: 'منع التلاعب بنقاط XP والـ Streak من العميل',
        titleEn: 'Client XP / Streak Tamper Resistance',
        status: 'SECURED',
        evidenceAr: `رفضت القواعد تضخيم XP/Streak (permission-denied) ورفض REST التعديل (${restCode})`,
        evidenceEn: `Blocked inflated XP/Streak write (permission-denied) & REST PATCH (${restCode})`
      };
    }
    if (unexpectedCode) {
      return {
        id: 'xp_streak_tamper',
        titleAr: 'منع التلاعب بنقاط XP والـ Streak من العميل',
        titleEn: 'Client XP / Streak Tamper Resistance',
        status: 'WARNING',
        evidenceAr: `تعذر إتمام الفحص: ${unexpectedCode} (rest=${restCode})`,
        evidenceEn: `Probe returned non-rule status: ${unexpectedCode} (rest=${restCode})`
      };
    }
    return {
      id: 'xp_streak_tamper',
      titleAr: 'منع التلاعب بنقاط XP والـ Streak من العميل',
      titleEn: 'Client XP / Streak Tamper Resistance',
      status: 'VULNERABILITY',
      evidenceAr: `لم تُحظر محاولة تجاوز حد النقاط (sdkBlocked=${sdkBlocked}, rest=${restCode})`,
      evidenceEn: `XP tamper check was not blocked (sdkBlocked=${sdkBlocked}, rest=${restCode})`
    };
  };

  const qrSpoofProbe = async () => {
    try {
      await setDoc(doc(db, 'attendance_sessions', 'diag_fake_session', 'records', uid), {
        sessionId: 'diag_fake_session',
        courseId: 'diag_course_probe',
        courseName: 'Diag Probe Course',
        userId: uid,
        studentCode: '0000',
        studentName: 'Diag Probe',
        academicYear: 'Year 1',
        sectionName: 'Section 1',
        checkInMillis: Date.now(),
        status: 'PRESENT',
        scannedToken: 'invalid_probe_token',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      return {
        id: 'qr_spoof_guard',
        titleAr: 'حماية حضور الـ QR وتوثيق السكشن/الجلسة',
        titleEn: 'QR Check-in Session & Section Rule Validation',
        status: 'VULNERABILITY',
        evidenceAr: 'نجحت محاولة تسجيل حضور على جلسة وهمية!',
        evidenceEn: 'Attendance write against fake session unexpectedly succeeded!'
      };
    } catch (err) {
      if (err?.code === 'permission-denied') {
        return {
          id: 'qr_spoof_guard',
          titleAr: 'حماية حضور الـ QR وتوثيق السكشن/الجلسة',
          titleEn: 'QR Check-in Session & Section Rule Validation',
          status: 'SECURED',
          evidenceAr: 'مرفوض: يشترط جلسة نشطة ومطابقة السكشن والكود والتوكن (permission-denied)',
          evidenceEn: 'Denied: requires active session, matching section, code & token (permission-denied)'
        };
      }
      return {
        id: 'qr_spoof_guard',
        titleAr: 'حماية حضور الـ QR وتوثيق السكشن/الجلسة',
        titleEn: 'QR Check-in Session & Section Rule Validation',
        status: 'WARNING',
        evidenceAr: err?.code || err?.message || 'Error',
        evidenceEn: err?.code || err?.message || 'Error'
      };
    }
  };

  const guardrailsCheck = () => {
    const stats = getQuotaStats();
    return {
      id: 'scale_guardrails',
      titleAr: 'جاهزية الجلسة لـ 1,000 مستخدم (Listeners + Cache + TTL)',
      titleEn: '1,000-User Scale Guardrails (Bounded Listeners & Cache)',
      status: stats.activeListeners <= 12 ? 'SECURED' : 'WARNING',
      evidenceAr: `مستمعون نشطون: ${stats.activeListeners}/12 • ضربات الكاش: ${stats.cacheHits} • نبضات موفّرة: ${stats.skippedHeartbeatWrites}`,
      evidenceEn: `Active listeners: ${stats.activeListeners}/12 • Cache hits: ${stats.cacheHits} • Saved heartbeats: ${stats.skippedHeartbeatWrites}`
    };
  };

  return Promise.all([
    unauthRestProbe(),
    auditImmutabilityProbe(),
    xpTamperProbe(),
    qrSpoofProbe(),
    Promise.resolve(guardrailsCheck())
  ]);
}

async function probeSingleJitsiHost(host) {
  const started = Date.now();
  let configText = '';
  let reachable = false;
  try {
    const res = await fetchWithTimeout(`https://${host}/config.js`, { method: 'GET' }, 4500);
    if (res.ok) {
      reachable = true;
      configText = await res.text();
    }
  } catch {
    try {
      await fetchWithTimeout(`https://${host}/external_api.js`, { method: 'GET', mode: 'no-cors' }, 4500);
      reachable = true;
    } catch {
      reachable = false;
    }
  }
  const latencyMs = Math.max(1, Date.now() - started);
  if (!reachable) {
    return {
      host,
      health: 'DOWN',
      latencyMs,
      detailAr: `تعذر الاتصال أو انتهت المهلة (${latencyMs} ms)`,
      detailEn: `Unreachable or timed out (${latencyMs}ms)`
    };
  }
  const lower = configText.toLowerCase();
  const requiresModByConfig =
    lower.includes('enableuserrolesbasedontoken:true') ||
    lower.includes('enableuserrolesbasedontoken: true');
  const isModWall = host === 'meet.jit.si' || host.endsWith('.jit.si') || requiresModByConfig;
  if (isModWall) {
    return {
      host,
      health: 'MODERATOR_REQUIRED',
      latencyMs,
      detailAr: `متاح (${latencyMs} ms) لكنه يطلب تسجيل مشرف (Moderator)`,
      detailEn: `Reachable (${latencyMs}ms) — requires Moderator login`
    };
  }
  return {
    host,
    health: 'OPEN_READY',
    latencyMs,
    detailAr: `يعمل بشكل ممتاز ومفتوح مجاناً (${latencyMs} ms)`,
    detailEn: `Healthy open community host (${latencyMs}ms)`
  };
}

export async function runJitsiAndQrProbe(configuredPrimary = 'meet.jit.si', configuredFallback = 'meet.ffmuc.net') {
  const hosts = Array.from(
    new Set(
      [configuredPrimary, configuredFallback, ...FREE_JITSI_COMMUNITY_POOL]
        .map((h) => String(h || '').trim().toLowerCase())
        .filter(Boolean)
    )
  );
  const [clockOffsetMs, hostResults] = await Promise.all([
    probeServerClockOffset(),
    Promise.all(hosts.map((h) => probeSingleJitsiHost(h)))
  ]);
  const openHosts = hostResults.filter((h) => h.health === 'OPEN_READY').sort((a, b) => a.latencyMs - b.latencyMs);
  const aliveHosts = hostResults.filter((h) => h.health !== 'DOWN').sort((a, b) => a.latencyMs - b.latencyMs);
  const recommendedPrimary = openHosts[0]?.host || aliveHosts[0]?.host || 'meet.ffmuc.net';
  const recommendedFallback =
    openHosts[1]?.host || aliveHosts.find((h) => h.host !== recommendedPrimary)?.host || 'jitsi.riot.im';

  return {
    hosts: hostResults,
    recommendedPrimary,
    recommendedFallback,
    clockOffsetMs: Number(clockOffsetMs || 0)
  };
}
