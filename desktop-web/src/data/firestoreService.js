import {
  collection,
  collectionGroup,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocFromServer,
  getDocs,
  increment,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch
} from 'firebase/firestore';
import {
  assertCleanText,
  base64ToUint8,
  CHUNK_RAW_BYTES,
  compressImageFileToBase64,
  extractGoogleDriveFolder,
  isValidId,
  MAX_INLINE_COURSE_FILE_BYTES,
  readFileAsBoundedBase64Attachment,
  sanitizeText,
  sha256Hex,
  uint8ToBase64,
  UserValidationError,
  validateBoundedText,
  validateJitsiDomain,
  validateOptionalHttpsUrl,
  validateSelectedUploadFile
} from '../security/validators';
import {
  departmentsMatch,
  expandSectionScopeKeys,
  normalizeArabicName,
  normalizeSectionKey,
  normalizeStudentCode,
  parseQrAttendancePayload,
  sectionsMatch,
  sha256HexString,
  yearsMatch
} from '../utils/arabicNormalize';
import {
  buildOfficialRenewable2026Timetable,
  OFFICIAL_RENEWABLE_DEPT,
  OFFICIAL_RENEWABLE_SECTION_SCOPE,
  OFFICIAL_RENEWABLE_TIMETABLE_ID,
  OFFICIAL_RENEWABLE_YEAR
} from './timetablePreset';
import {
  clearAllBlobCaches,
  DEPARTMENTS_CACHE_KEY,
  getCachedCourseBytes,
  getCachedQuizImage,
  HOME_SUMMARY_TTL_MS,
  invalidateCourseCache,
  invalidateQuizCache,
  invalidateTimetableCaches,
  putCachedCourseBytes,
  putCachedQuizImage,
  readMemoryTtl,
  readTimetableCache,
  readTtlJson,
  SECTIONS_CACHE_KEY,
  SETTINGS_CACHE_TTL_MS,
  writeMemoryTtl,
  writeTimetableCache,
  writeTtlJson
} from './webCacheService';
import {
  estimatedServerNowMillis,
  recordCacheHit,
  recordRead,
  recordSkippedHeartbeat,
  recordSnapshotReads,
  recordWrite,
  trackListenerOpen,
  updateServerClockOffset
} from './sessionQuotaTracker';

export const BOOTSTRAPPED_SUPER_ADMIN_EMAIL = 'fvathyvhmed@gmail.com';
const EMAIL_REGEX = /^[a-z0-9_.+-]+@[a-z0-9.-]+\.[a-z]{2,}$/;
const HEARTBEAT_COOLDOWN_MS = 30 * 60 * 1000;

function trackedSnapshot(collectionName, queryOrRef, onSnap, onError) {
  const closeTrack = trackListenerOpen();
  const unsub = onSnapshot(
    queryOrRef,
    (snap) => {
      if (snap && typeof snap.size === 'number') {
        recordSnapshotReads(collectionName, snap);
      } else if (snap) {
        recordRead(collectionName, snap.exists?.() ? 1 : 0, Boolean(snap.metadata?.fromCache));
      }
      onSnap(snap);
    },
    onError
  );
  return () => {
    closeTrack();
    unsub();
  };
}

export async function probeServerClockOffset() {
  const tryUrl = async (url) => {
    const res = await fetch(url, { method: 'HEAD', cache: 'no-store' });
    const dateHdr = res.headers?.get?.('Date');
    if (!dateHdr) return null;
    const serverMs = Date.parse(dateHdr);
    if (!Number.isFinite(serverMs) || serverMs <= 0) return null;
    const offset = serverMs - Date.now();
    updateServerClockOffset(offset);
    return offset;
  };
  try {
    const offset = await tryUrl('https://www.googleapis.com/generate_204');
    if (offset !== null) return offset;
  } catch {
    // Fallback to same-origin header
  }
  try {
    if (typeof window !== 'undefined' && window.location?.origin) {
      const fallback = await tryUrl(`${window.location.origin}/`);
      if (fallback !== null) return fallback;
    }
  } catch {
    // Non-fatal
  }
  return 0;
}

export function normalizeUserRole(raw) {
  const upper = String(raw || '')
    .trim()
    .toUpperCase()
    .replace(/[-\s]+/g, '_');
  if (upper === 'SUPER_ADMIN' || upper === 'SUPERADMIN') return 'SUPER_ADMIN';
  if (upper === 'ADMIN') return 'ADMIN';
  if (upper === 'DOCTOR' || upper === 'TA' || upper === 'INSTRUCTOR' || upper === 'TEACHING_ASSISTANT') return 'DOCTOR';
  return 'STUDENT';
}

export function cleanScopeList(list, maxLen = 40) {
  return Array.from(
    new Set(
      (Array.isArray(list) ? list : [])
        .map((v) => sanitizeText(String(v || '')).slice(0, 80))
        .filter(Boolean)
    )
  ).slice(0, maxLen);
}

export function hasDoctorScope(userProfile) {
  if (!userProfile) return false;
  return (
    (Array.isArray(userProfile.assignedDepartmentIds) && userProfile.assignedDepartmentIds.length > 0) ||
    (Array.isArray(userProfile.assignedYears) && userProfile.assignedYears.length > 0) ||
    (Array.isArray(userProfile.assignedCourseIds) && userProfile.assignedCourseIds.length > 0)
  );
}

export function matchesDoctorScope(userProfile, item) {
  if (!hasDoctorScope(userProfile) || !item) return false;
  const docCourses = Array.isArray(userProfile.assignedCourseIds) ? userProfile.assignedCourseIds : [];
  const docDepts = Array.isArray(userProfile.assignedDepartmentIds) ? userProfile.assignedDepartmentIds : [];
  const docYears = Array.isArray(userProfile.assignedYears) ? userProfile.assignedYears : [];

  const itemCourseId = item.courseId || (item.materialType ? item.id : '');
  if (itemCourseId && docCourses.includes(itemCourseId)) return true;

  const itemDeptId = item.departmentId || '';
  const itemYear = item.academicYear || '';
  if (docDepts.length === 0 && docYears.length === 0) return false;

  const deptOk =
    docDepts.length === 0 ||
    (itemDeptId ? docDepts.includes(itemDeptId) : docYears.length > 0 && Boolean(itemYear));
  const yearOk =
    docYears.length === 0 ||
    (Boolean(itemYear) &&
      docYears.some((y) => y.trim().toLowerCase() === String(itemYear).trim().toLowerCase()));

  return deptOk && yearOk;
}

export function canManageAcademicItem(userProfile, userRole, item) {
  const role = normalizeUserRole(userRole);
  if (role === 'SUPER_ADMIN' || role === 'ADMIN') return true;
  if (role === 'DOCTOR') return matchesDoctorScope(userProfile, item);
  return false;
}

export function matchesStudentScope(userProfile, userRole, item) {
  const role = normalizeUserRole(userRole);
  if (role === 'DOCTOR') return matchesDoctorScope(userProfile, item);
  if (role !== 'STUDENT') return true;
  if (!userProfile || !userProfile.placementCompleted) return true;

  const itemDeptId = item?.departmentId || '';
  const itemDeptName = item?.departmentName || '';
  const itemYear = item?.academicYear || '';
  const itemSection = item?.sectionKey || item?.sectionName || item?.section || '';

  const pDeptId = userProfile.departmentId || '';
  const pDeptName = userProfile.departmentName || '';
  const pYear = userProfile.academicYear || '';
  const pSection = userProfile.sectionKey || userProfile.sectionName || '';

  const deptMatches =
    (!itemDeptId && !itemDeptName) ||
    itemDeptId.toUpperCase() === 'ALL' ||
    itemDeptName.toUpperCase() === 'ALL' ||
    (!pDeptId && !pDeptName) ||
    (pDeptId && itemDeptId === pDeptId) ||
    (pDeptName && itemDeptName.trim().toLowerCase() === pDeptName.trim().toLowerCase());

  const yearMatches =
    !itemYear ||
    itemYear.toUpperCase() === 'ALL' ||
    !pYear ||
    itemYear.trim().toLowerCase() === pYear.trim().toLowerCase();

  const sectionMatches = sectionsMatch(pSection, itemSection);

  return deptMatches && yearMatches && sectionMatches;
}

export function matchesNotificationScope(notification, currentUid, userProfile, userRole) {
  if (normalizeUserRole(userRole) !== 'STUDENT') return true;
  if (!notification) return false;
  if (notification.targetUid === currentUid) return true;
  if (notification.targetUid !== 'ALL') return false;
  return matchesStudentScope(userProfile, userRole, {
    departmentId: notification.targetDepartmentId,
    departmentName: notification.targetDepartmentName,
    academicYear: notification.targetYear,
    sectionName: notification.targetSection
  });
}

function allowedStudentYears(studentYear) {
  const clean = sanitizeText(studentYear || '').slice(0, 40);
  return clean && clean.toUpperCase() !== 'ALL' ? ['ALL', clean] : ['ALL'];
}

export function currentUtcDayKey() {
  return new Date().toISOString().slice(0, 10);
}

function makeShortId(prefix) {
  const rand = crypto.randomUUID ? crypto.randomUUID().replace(/-/g, '') : `${Date.now()}${Math.random().toString(36).slice(2)}`;
  return `${prefix}_${rand.slice(0, 20)}`;
}

const PUBLIC_SETTINGS_CACHE_KEY = 'unicore_public_settings_v1';

export const DEFAULT_SYSTEM_SETTINGS = {
  dailyAiLimitPerUser: 20,
  dailyWriteLimitPerUser: 100,
  maxFileUploadBytes: 5_242_880,
  aiEnabled: true,
  zeroCostLockActive: false,
  pomodoroFocusMinutes: 25,
  pomodoroBreakMinutes: 5,
  scheduleImportUrl: '',
  showAttendanceInProgress: true,
  progressAttendanceWeight: 25,
  jitsiDomain: 'meet.jit.si',
  jitsiFallbackDomain: 'meet.ffmuc.net',
  footerDevelopedBy: '',
  footerPoweredBy: 'Powered by UniCore',
  footerDirectedBy: '',
  creditsTypewriterEnabled: true,
  creditsPlacements: ['ALL']
};

export function normalizeCreditsPlacements(raw) {
  const allowed = new Set(['ALL', 'LOGIN', 'HOME', 'COURSES', 'CHALLENGES', 'PROFILE', 'NONE']);
  const arr = Array.isArray(raw)
    ? raw.map((v) => String(v || '').trim().toUpperCase()).filter((v) => allowed.has(v))
    : [];
  return arr.length > 0 ? Array.from(new Set(arr)) : ['ALL'];
}

export function getCachedPublicSystemSettings() {
  const ttlData = readTtlJson(PUBLIC_SETTINGS_CACHE_KEY, SETTINGS_CACHE_TTL_MS);
  if (ttlData && typeof ttlData === 'object') {
    return {
      ...DEFAULT_SYSTEM_SETTINGS,
      ...ttlData,
      creditsTypewriterEnabled: ttlData.creditsTypewriterEnabled !== false,
      creditsPlacements: normalizeCreditsPlacements(ttlData.creditsPlacements)
    };
  }
  try {
    const raw = localStorage.getItem(PUBLIC_SETTINGS_CACHE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      const unwrapped = parsed && typeof parsed === 'object' && 'data' in parsed ? parsed.data : parsed;
      if (unwrapped && typeof unwrapped === 'object') {
        return {
          ...DEFAULT_SYSTEM_SETTINGS,
          ...unwrapped,
          creditsTypewriterEnabled: unwrapped.creditsTypewriterEnabled !== false,
          creditsPlacements: normalizeCreditsPlacements(unwrapped.creditsPlacements)
        };
      }
    }
  } catch {
    // Default below
  }
  return { ...DEFAULT_SYSTEM_SETTINGS };
}

function cachePublicSystemSettings(settings) {
  writeTtlJson(PUBLIC_SETTINGS_CACHE_KEY, {
    dailyAiLimitPerUser: settings?.dailyAiLimitPerUser ?? DEFAULT_SYSTEM_SETTINGS.dailyAiLimitPerUser,
    dailyWriteLimitPerUser: settings?.dailyWriteLimitPerUser ?? DEFAULT_SYSTEM_SETTINGS.dailyWriteLimitPerUser,
    maxFileUploadBytes: settings?.maxFileUploadBytes ?? DEFAULT_SYSTEM_SETTINGS.maxFileUploadBytes,
    aiEnabled: settings?.aiEnabled !== false,
    zeroCostLockActive: Boolean(settings?.zeroCostLockActive),
    pomodoroFocusMinutes: settings?.pomodoroFocusMinutes ?? 25,
    pomodoroBreakMinutes: settings?.pomodoroBreakMinutes ?? 5,
    scheduleImportUrl: settings?.scheduleImportUrl || '',
    showAttendanceInProgress: settings?.showAttendanceInProgress !== false,
    progressAttendanceWeight: settings?.progressAttendanceWeight ?? 25,
    jitsiDomain: settings?.jitsiDomain || 'meet.jit.si',
    jitsiFallbackDomain: settings?.jitsiFallbackDomain ?? 'meet.ffmuc.net',
    footerDevelopedBy: settings?.footerDevelopedBy || '',
    footerPoweredBy: settings?.footerPoweredBy || 'Powered by UniCore',
    footerDirectedBy: settings?.footerDirectedBy || '',
    creditsTypewriterEnabled: settings?.creditsTypewriterEnabled !== false,
    creditsPlacements: normalizeCreditsPlacements(settings?.creditsPlacements)
  });
}

export async function fetchPublicSystemSettings(db, fromServer = false) {
  if (!fromServer) {
    const fresh = readTtlJson(PUBLIC_SETTINGS_CACHE_KEY, SETTINGS_CACHE_TTL_MS);
    if (fresh && typeof fresh === 'object') {
      return {
        ...DEFAULT_SYSTEM_SETTINGS,
        ...fresh,
        creditsTypewriterEnabled: fresh.creditsTypewriterEnabled !== false,
        creditsPlacements: normalizeCreditsPlacements(fresh.creditsPlacements)
      };
    }
  }
  const cached = getCachedPublicSystemSettings();
  if (!db) return cached;
  try {
    const ref = doc(db, 'system_settings', 'global');
    const snap = fromServer ? await getDocFromServer(ref) : await getDoc(ref);
    recordRead('system_settings', snap.exists() ? 1 : 0, Boolean(snap.metadata?.fromCache));
    if (snap.exists()) {
      const data = snap.data() || {};
      const merged = {
        ...DEFAULT_SYSTEM_SETTINGS,
        ...data,
        creditsTypewriterEnabled: data.creditsTypewriterEnabled !== false,
        creditsPlacements: normalizeCreditsPlacements(data.creditsPlacements)
      };
      cachePublicSystemSettings(merged);
      return merged;
    }
  } catch {
    // Return cached fallback when offline or blocked
  }
  return cached;
}

function emitRefCacheUpdated(target, payload = null) {
  if (typeof window === 'undefined' || typeof window.dispatchEvent !== 'function') return;
  try {
    window.dispatchEvent(new CustomEvent('unicore:ref-updated', { detail: { target, payload } }));
  } catch {
    // Non-fatal
  }
}

function removeLocalCacheKey(key) {
  try {
    localStorage.removeItem(key);
  } catch {
    // Non-fatal
  }
}

export async function forceRefreshServerCache(db) {
  await clearAllBlobCaches();
  const settings = await fetchPublicSystemSettings(db, true);
  emitRefCacheUpdated('all', settings);
  return settings;
}

export function isValidJitsiRoomName(roomName) {
  const clean = String(roomName || '').trim();
  return clean.length >= 6 && clean.length <= 64 && /^[a-zA-Z0-9-]+$/.test(clean);
}

export function generateSafeJitsiRoomName(seed = '') {
  const slug = String(seed || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 14);
  const rand = crypto.randomUUID
    ? crypto.randomUUID().replace(/-/g, '').toLowerCase()
    : `${Date.now().toString(36)}${Math.random().toString(36).slice(2)}`.replace(/[^a-z0-9]/g, '');
  const prefix = slug ? `unicore-${slug}` : 'unicore-live';
  return `${prefix}-${rand.slice(0, 12)}`.slice(0, 48);
}

function timestampSec(ts) {
  if (!ts) return Number.MAX_SAFE_INTEGER;
  if (typeof ts.seconds === 'number') return ts.seconds;
  if (typeof ts.toMillis === 'function') return Math.floor(ts.toMillis() / 1000);
  return Number.MAX_SAFE_INTEGER;
}

export function archiveMonthMeta(dateMs = Date.now()) {
  const d = new Date(Number(dateMs) || Date.now());
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const key = `${y}-${m}`;
  const label = d.toLocaleDateString('en-US', { month: 'long', year: 'numeric' });
  return { key, label };
}

export async function logAuditEvent(db, auth, action, severity, targetPath, details) {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const logId = makeShortId('log');
  const rawLabel = sanitizeText(auth.currentUser?.displayName || auth.currentUser?.email || uid).slice(0, 80);
  const actorLabel = rawLabel.length >= 2 ? rawLabel : 'user';
  try {
    await setDoc(doc(db, 'audit_logs', logId), {
      actorUid: uid,
      actorLabel,
      action,
      severity: severity || 'INFO',
      targetPath: String(targetPath || 'unknown').slice(0, 180) || 'unknown',
      details: sanitizeText(details).slice(0, 400) || 'Security event',
      createdAt: serverTimestamp()
    });
  } catch {
    // Non-fatal audit write failure
  }
}

const SESSION_CACHE_PREFIX = 'unicore_session_meta_v1_';

export function getCachedUserRole(uid) {
  if (!uid) return null;
  try {
    const raw = localStorage.getItem(`${SESSION_CACHE_PREFIX}${uid}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (['STUDENT', 'DOCTOR', 'ADMIN', 'SUPER_ADMIN'].includes(parsed?.role)) {
      return parsed.role;
    }
  } catch {
    // ignore
  }
  return null;
}

function readSessionMeta(uid) {
  try {
    const raw = localStorage.getItem(`${SESSION_CACHE_PREFIX}${uid}`);
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

function writeSessionMeta(uid, patch) {
  try {
    const next = { ...readSessionMeta(uid), ...patch };
    localStorage.setItem(`${SESSION_CACHE_PREFIX}${uid}`, JSON.stringify(next));
  } catch {
    // non-fatal
  }
}

export async function ensureUserSessionProfile(db, auth) {
  const user = auth.currentUser;
  if (!user?.uid) throw new Error('Not authenticated');
  const uid = user.uid;
  const today = currentUtcDayKey();
  const normalizedEmail = (user.email || '').trim().toLowerCase();
  const isBootstrappedSuperAdmin =
    normalizedEmail === BOOTSTRAPPED_SUPER_ADMIN_EMAIL && user.emailVerified === true;
  const sessionMeta = readSessionMeta(uid);

  try {
    const [hasSuperAdminDoc, hasAdminDoc, doctorDoc, userSnap] = await Promise.all([
      isBootstrappedSuperAdmin
        ? Promise.resolve(true)
        : getDoc(doc(db, 'super_admins', uid))
            .then((s) => s.exists())
            .catch(() => false),
      getDoc(doc(db, 'admins', uid))
        .then((s) => s.exists())
        .catch(() => false),
      getDoc(doc(db, 'doctors', uid))
        .then((s) => (s.exists() ? s.data() : null))
        .catch(() => null),
      getDoc(doc(db, 'users', uid))
        .then((s) => {
          recordRead('users', s.exists() ? 1 : 0, Boolean(s.metadata?.fromCache));
          return s;
        })
        .catch(() => null)
    ]);

    const existingDocRole = normalizeUserRole(userSnap?.exists() ? userSnap.data()?.role : 'STUDENT');
    const resolvedRole =
      isBootstrappedSuperAdmin || hasSuperAdminDoc || existingDocRole === 'SUPER_ADMIN'
        ? 'SUPER_ADMIN'
        : hasAdminDoc || existingDocRole === 'ADMIN'
          ? 'ADMIN'
          : doctorDoc || existingDocRole === 'DOCTOR'
            ? 'DOCTOR'
            : 'STUDENT';

    if (isBootstrappedSuperAdmin && !sessionMeta.superBootstrapped) {
      try {
        const superRef = doc(db, 'super_admins', uid);
        const settingsRef = doc(db, 'system_settings', 'global');
        const [superSnap, settingsSnap] = await Promise.all([getDoc(superRef), getDoc(settingsRef)]);
        recordRead('super_admins', 1, Boolean(superSnap.metadata?.fromCache));
        recordRead('system_settings', 1, Boolean(settingsSnap.metadata?.fromCache));
        await Promise.all([
          !superSnap.exists()
            ? setDoc(superRef, {
                userId: uid,
                email: normalizedEmail || BOOTSTRAPPED_SUPER_ADMIN_EMAIL,
                createdAt: serverTimestamp(),
                updatedAt: serverTimestamp()
              }).then(() => recordWrite(1))
            : Promise.resolve(),
          !settingsSnap.exists()
            ? setDoc(settingsRef, {
                dailyAiLimitPerUser: 20,
                dailyWriteLimitPerUser: 100,
                maxFileUploadBytes: 5_242_880,
                aiEnabled: true,
                zeroCostLockActive: false,
                updatedBy: uid,
                createdAt: serverTimestamp(),
                updatedAt: serverTimestamp()
              }).then(() => recordWrite(1))
            : Promise.resolve()
        ]);
        writeSessionMeta(uid, { superBootstrapped: true });
      } catch {
        // non-fatal when offline
      }
    }

    // Create /users/{uid} as STUDENT (or SUPER_ADMIN for bootstrapped Super Admin)
    const userRef = doc(db, 'users', uid);
    let cleanName = sanitizeText(user.displayName || 'UniCore Learner').slice(0, 60);
    if (cleanName.length < 2) cleanName = 'Learner';

    const nowMs = Date.now();
    if (userSnap && !userSnap.exists()) {
      const newProfile = {
        userId: uid,
        displayName: cleanName,
        role: isBootstrappedSuperAdmin ? 'SUPER_ADMIN' : 'STUDENT',
        aiCallsToday: 0,
        writesToday: 0,
        quotaDayKey: today,
        lastActiveAtMillis: nowMs,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      await setDoc(userRef, newProfile);
      recordWrite(1);
      writeSessionMeta(uid, { lastActiveSyncMs: nowMs });
    } else if (userSnap && userSnap.exists()) {
      const data = userSnap.data() || {};
      const needsQuotaReset = data.quotaDayKey !== today;
      const needsRolePromo = isBootstrappedSuperAdmin && existingDocRole !== 'SUPER_ADMIN';
      const lastSyncMs = Number(sessionMeta.lastActiveSyncMs || 0);
      const heartbeatDue = nowMs - lastSyncMs >= HEARTBEAT_COOLDOWN_MS || !data.lastActiveAtMillis;
      if (needsQuotaReset || needsRolePromo || heartbeatDue) {
        const updates = {
          lastActiveAtMillis: nowMs,
          updatedAt: serverTimestamp()
        };
        if (needsQuotaReset) {
          updates.aiCallsToday = 0;
          updates.writesToday = 0;
          updates.quotaDayKey = today;
        }
        if (needsRolePromo) {
          updates.role = 'SUPER_ADMIN';
        }
        await updateDoc(userRef, updates)
          .then(() => {
            recordWrite(1);
            writeSessionMeta(uid, { lastActiveSyncMs: nowMs });
          })
          .catch(() => {});
      } else {
        recordSkippedHeartbeat();
      }
    }

    // Isolated PII in /users/{uid}/private/pii (skip lookup if already cached)
    if (!sessionMeta.piiSaved) {
      try {
        const piiRef = doc(db, 'users', uid, 'private', 'pii');
        if (!(await getDoc(piiRef)).exists()) {
          await setDoc(piiRef, {
            userId: uid,
            email: (normalizedEmail || 'unknown@unicore.edu').slice(0, 120),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp()
          });
        }
        writeSessionMeta(uid, { piiSaved: true });
      } catch {
        // ignore offline error
      }
    }

    const effectiveRole = resolvedRole;

    writeSessionMeta(uid, { role: effectiveRole });

    if (sessionMeta.lastAuditDay !== today) {
      logAuditEvent(
        db,
        auth,
        'AUTH_SUCCESS',
        'INFO',
        `users/${uid}`,
        `Desktop/Web session initialized with role ${effectiveRole}.`
      )
        .then(() => writeSessionMeta(uid, { lastAuditDay: today }))
        .catch(() => {});
    }

    return effectiveRole;
  } catch (err) {
    const cachedRole = getCachedUserRole(uid);
    if (cachedRole) return cachedRole;
    throw err;
  }
}

export async function incrementDailyCounter(db, uid, isAi) {
  await updateDoc(doc(db, 'users', uid), {
    [isAi ? 'aiCallsToday' : 'writesToday']: increment(1),
    quotaDayKey: currentUtcDayKey(),
    updatedAt: serverTimestamp()
  });
  recordWrite(1);
}

// --- Real-time Subscriptions ---

export function subscribeUserProfile(db, uid, onData, onError) {
  return trackedSnapshot(
    'users',
    doc(db, 'users', uid),
    (snap) => onData(snap.exists() ? { id: snap.id, ...snap.data() } : null),
    onError
  );
}

export function subscribeSystemSettings(db, onData) {
  let active = true;
  const fresh = readTtlJson(PUBLIC_SETTINGS_CACHE_KEY, SETTINGS_CACHE_TTL_MS);
  if (fresh && typeof fresh === 'object') {
    onData({
      ...DEFAULT_SYSTEM_SETTINGS,
      ...fresh,
      creditsTypewriterEnabled: fresh.creditsTypewriterEnabled !== false,
      creditsPlacements: normalizeCreditsPlacements(fresh.creditsPlacements)
    });
  } else {
    fetchPublicSystemSettings(db, false)
      .then((settings) => {
        if (active && settings) onData(settings);
      })
      .catch(() => {});
  }
  const onRefUpdate = (ev) => {
    const target = ev?.detail?.target;
    if (target !== 'system_settings' && target !== 'all') return;
    if (ev?.detail?.payload) {
      onData(ev.detail.payload);
      return;
    }
    fetchPublicSystemSettings(db, true)
      .then((settings) => {
        if (active && settings) onData(settings);
      })
      .catch(() => {});
  };
  if (typeof window !== 'undefined') {
    window.addEventListener('unicore:ref-updated', onRefUpdate);
  }
  return () => {
    active = false;
    if (typeof window !== 'undefined') {
      window.removeEventListener('unicore:ref-updated', onRefUpdate);
    }
  };
}

export function subscribeCourses(db, isAdmin, studentYear, onData, onError) {
  const q = isAdmin
    ? query(collection(db, 'courses'), limit(150))
    : query(
        collection(db, 'courses'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(150)
      );
  return trackedSnapshot(
    'courses',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
      onData(list);
    },
    onError
  );
}

async function fetchDepartmentsOneShot(db, forceServer = false) {
  if (!forceServer) {
    const cached = readTtlJson(DEPARTMENTS_CACHE_KEY, SETTINGS_CACHE_TTL_MS);
    if (Array.isArray(cached)) return cached;
  }
  const snap = await getDocs(query(collection(db, 'departments'), limit(50)));
  recordRead('departments', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => timestampSec(a.createdAt) - timestampSec(b.createdAt));
  writeTtlJson(DEPARTMENTS_CACHE_KEY, list);
  return list;
}

export function subscribeDepartments(db, onData, onError) {
  let active = true;
  fetchDepartmentsOneShot(db, false)
    .then((list) => {
      if (active) onData(list);
    })
    .catch((err) => onError?.(err));
  const onRefUpdate = (ev) => {
    const target = ev?.detail?.target;
    if (target !== 'departments' && target !== 'all') return;
    fetchDepartmentsOneShot(db, true)
      .then((list) => {
        if (active) onData(list);
      })
      .catch((err) => onError?.(err));
  };
  if (typeof window !== 'undefined') {
    window.addEventListener('unicore:ref-updated', onRefUpdate);
  }
  return () => {
    active = false;
    if (typeof window !== 'undefined') {
      window.removeEventListener('unicore:ref-updated', onRefUpdate);
    }
  };
}

export function subscribeDriveFolders(db, isAdmin, studentYear, onData, onError) {
  const q = isAdmin
    ? query(collection(db, 'drive_folders'), limit(100))
    : query(collection(db, 'drive_folders'), where('academicYear', 'in', allowedStudentYears(studentYear)), limit(100));
  return trackedSnapshot(
    'drive_folders',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
      onData(list);
    },
    onError
  );
}

export function subscribeQuizzes(db, isAdmin, studentYear, onData, onError) {
  const cacheKey = `quizzes_${isAdmin}_${String(studentYear || '').trim()}`;
  const q = isAdmin
    ? query(collection(db, 'quizzes'), limit(100))
    : query(
        collection(db, 'quizzes'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(100)
      );
  return trackedSnapshot(
    'quizzes',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadQuizzesTtl(db, isAdmin, studentYear, force = false) {
  const cacheKey = `quizzes_${isAdmin}_${String(studentYear || '').trim()}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isAdmin
    ? query(collection(db, 'quizzes'), limit(100))
    : query(
        collection(db, 'quizzes'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(100)
      );
  const snap = await getDocs(q);
  recordRead('quizzes', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
  writeMemoryTtl(cacheKey, list);
  return list;
}

export function subscribeQuizAttempts(db, uid, isAdmin, onData, onError) {
  const cacheKey = `quiz_attempts_${uid}_${isAdmin}`;
  const q = isAdmin
    ? query(collection(db, 'quiz_attempts'), limit(120))
    : query(collection(db, 'quiz_attempts'), where('userId', '==', uid), limit(120));
  return trackedSnapshot(
    'quiz_attempts',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.updatedAt) - timestampSec(a.updatedAt));
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadQuizAttemptsTtl(db, uid, isAdmin, force = false) {
  const cacheKey = `quiz_attempts_${uid}_${isAdmin}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isAdmin
    ? query(collection(db, 'quiz_attempts'), limit(120))
    : query(collection(db, 'quiz_attempts'), where('userId', '==', uid), limit(120));
  const snap = await getDocs(q);
  recordRead('quiz_attempts', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => timestampSec(b.updatedAt) - timestampSec(a.updatedAt));
  writeMemoryTtl(cacheKey, list);
  return list;
}

export function subscribeVerifiedFiles(db, uid, onData, onError) {
  return trackedSnapshot(
    'user_files',
    query(collection(db, 'users', uid, 'files'), limit(100)),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
      onData(list);
    },
    onError
  );
}

export function subscribeNotifications(db, uid, isAdmin, studentYear, onData, onError) {
  if (isAdmin) {
    return trackedSnapshot(
      'notifications',
      query(collection(db, 'notifications'), limit(100)),
      (snap) => {
        const list = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
        onData(list);
      },
      onError
    );
  }

  let personalList = [];
  let sharedList = [];
  const emitMerged = () => {
    const map = new Map();
    [...personalList, ...sharedList].forEach((n) => map.set(n.id, n));
    const merged = Array.from(map.values()).sort(
      (a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt)
    );
    onData(merged);
  };

  const u1 = trackedSnapshot(
    'notifications',
    query(collection(db, 'notifications'), where('targetUid', '==', uid), limit(40)),
    (snap) => {
      personalList = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      emitMerged();
    },
    onError
  );
  const u2 = trackedSnapshot(
    'notifications',
    query(
      collection(db, 'notifications'),
      where('targetUid', '==', 'ALL'),
      where('targetYear', 'in', allowedStudentYears(studentYear)),
      limit(60)
    ),
    (snap) => {
      sharedList = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      emitMerged();
    },
    onError
  );

  return () => {
    u1();
    u2();
  };
}

export function subscribeSupportMessages(db, uid, role, onData, onError) {
  if (role === 'SUPER_ADMIN') {
    return trackedSnapshot(
      'support_messages',
      query(collection(db, 'support_messages'), limit(100)),
      (snap) => {
        const list = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => timestampSec(b.updatedAt || b.createdAt) - timestampSec(a.updatedAt || a.createdAt));
        onData(list);
      },
      onError
    );
  }

  if (role === 'ADMIN') {
    let studentList = [];
    let ownList = [];
    const emitMerged = () => {
      const map = new Map();
      [...studentList, ...ownList].forEach((m) => map.set(m.id, m));
      const merged = Array.from(map.values()).sort(
        (a, b) => timestampSec(b.updatedAt || b.createdAt) - timestampSec(a.updatedAt || a.createdAt)
      );
      onData(merged);
    };
    const u1 = trackedSnapshot(
      'support_messages',
      query(collection(db, 'support_messages'), where('channel', '==', 'STUDENT_TO_ADMIN'), limit(80)),
      (snap) => {
        studentList = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        emitMerged();
      },
      onError
    );
    const u2 = trackedSnapshot(
      'support_messages',
      query(collection(db, 'support_messages'), where('senderUid', '==', uid), limit(40)),
      (snap) => {
        ownList = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        emitMerged();
      },
      onError
    );
    return () => {
      u1();
      u2();
    };
  }

  return trackedSnapshot(
    'support_messages',
    query(collection(db, 'support_messages'), where('senderUid', '==', uid), limit(60)),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.updatedAt || b.createdAt) - timestampSec(a.updatedAt || a.createdAt));
      onData(list);
    },
    onError
  );
}

export function subscribeUsersDirectory(db, onData, onError) {
  return trackedSnapshot(
    'users',
    query(collection(db, 'users'), limit(150)),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => String(a.role).localeCompare(String(b.role)) || String(a.displayName).localeCompare(String(b.displayName)));
      onData(list);
    },
    onError
  );
}

export function subscribeRoleInvites(db, onData, onError) {
  return trackedSnapshot(
    'role_invites',
    query(collection(db, 'role_invites'), limit(100)),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
      onData(list);
    },
    onError
  );
}

export function subscribeAuditLogs(db, onData, onError) {
  const q = query(collection(db, 'audit_logs'), orderBy('createdAt', 'desc'), limit(50));
  return trackedSnapshot(
    'audit_logs',
    q,
    (snap) => onData(snap.docs.map((d) => ({ id: d.id, ...d.data() }))),
    onError
  );
}

// --- Write Operations ---

export async function sendNotification(
  db,
  auth,
  {
    title,
    body,
    category = 'ANNOUNCEMENT',
    targetUid = 'ALL',
    targetDepartmentId = null,
    targetDepartmentName = null,
    targetYear = 'ALL',
    targetSection = null,
    targetRoute = null,
    targetEntityId = null
  }
) {
  assertCleanText(`${title} ${body}`);
  const tRes = validateBoundedText(title, 'Notification title', 2, 100);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const bRes = validateBoundedText(body, 'Notification message', 2, 400);
  if (!bRes.valid) throw new UserValidationError(bRes.reason);
  const safeTarget = targetUid === 'ALL' ? 'ALL' : isValidId(targetUid) ? targetUid : null;
  if (!safeTarget) throw new UserValidationError('Invalid notification target.');

  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  let senderName = sanitizeText(auth.currentUser?.displayName || 'UniCore Admin').slice(0, 60);
  if (senderName.length < 2) senderName = 'Admin';

  const cleanYear = sanitizeText(targetYear || '').slice(0, 40) || 'ALL';
  const payload = {
    title: tRes.value,
    body: bRes.value,
    category,
    targetUid: safeTarget,
    targetYear: cleanYear,
    senderUid: uid,
    senderName,
    createdAt: serverTimestamp()
  };
  if (targetDepartmentId && isValidId(targetDepartmentId)) {
    payload.targetDepartmentId = targetDepartmentId;
  }
  if (targetDepartmentName && sanitizeText(targetDepartmentName).length >= 1) {
    payload.targetDepartmentName = sanitizeText(targetDepartmentName).slice(0, 80);
  }
  if (targetSection && sanitizeText(targetSection)) {
    payload.targetSection = sanitizeText(targetSection).slice(0, 40);
  }
  if (targetRoute && typeof targetRoute === 'string') {
    const cleanRoute = sanitizeText(targetRoute).slice(0, 40);
    if (cleanRoute) payload.targetRoute = cleanRoute;
  }
  if (targetEntityId && typeof targetEntityId === 'string') {
    const cleanEntity = String(targetEntityId).replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 128);
    if (cleanEntity) payload.targetEntityId = cleanEntity;
  }

  const notifId = makeShortId('notif');
  await setDoc(doc(db, 'notifications', notifId), payload);

  await logAuditEvent(db, auth, 'NOTIFICATION_SENT', 'INFO', `notifications/${notifId}`, `Sent ${category} notification to ${safeTarget}.`);
}

export async function createCourseWithOptionalFile(
  db,
  auth,
  {
    title,
    description,
    materialLink,
    materialType,
    file,
    departmentId,
    departmentName,
    academicYear,
    sectionName,
    videoUrl,
    videoTitle
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Sign in required.');
  assertCleanText(`${title} ${description} ${videoTitle || ''}`);
  const tRes = validateBoundedText(title, 'Course title', 3, 100);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const dRes = validateBoundedText(description, 'Description', 1, 600);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);
  const lRes = validateOptionalHttpsUrl(materialLink);
  if (!lRes.valid) throw new UserValidationError(lRes.reason);
  const vRes = validateOptionalHttpsUrl(videoUrl);
  if (!vRes.valid) throw new UserValidationError(vRes.reason);

  let validated = null;
  const encodedChunks = [];
  if (file) {
    validated = await validateSelectedUploadFile(file, MAX_INLINE_COURSE_FILE_BYTES);
    for (let offset = 0; offset < validated.bytes.length; offset += CHUNK_RAW_BYTES) {
      const slice = validated.bytes.subarray(offset, Math.min(offset + CHUNK_RAW_BYTES, validated.bytes.length));
      encodedChunks.push(uint8ToBase64(slice));
    }
    if (encodedChunks.length > 6) {
      throw new UserValidationError('Attached file exceeds maximum chunk count.');
    }
  }

  let instructorName = sanitizeText(auth.currentUser?.displayName || 'Instructor').slice(0, 60);
  if (instructorName.length < 2) instructorName = 'Instructor';

  const docRef = doc(collection(db, 'courses'));
  const payload = {
    title: tRes.value,
    description: dRes.value,
    instructorId: uid,
    instructorName,
    materialType: validated ? 'FILE' : materialType || 'NOTES',
    hasAttachment: Boolean(validated),
    published: !validated,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  if (lRes.value) payload.materialLink = lRes.value;
  if (vRes.value) payload.videoUrl = vRes.value;
  if (videoTitle && sanitizeText(videoTitle)) {
    payload.videoTitle = sanitizeText(videoTitle).slice(0, 120);
  }
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 2) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }
  payload.academicYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  if (sectionName && sanitizeText(sectionName)) {
    payload.sectionName = sanitizeText(sectionName).slice(0, 40);
  }
  if (validated) {
    payload.attachmentName = validated.originalName.slice(0, 140);
    payload.attachmentMimeType = validated.mimeType;
    payload.attachmentSizeBytes = validated.sizeBytes;
    payload.chunkCount = encodedChunks.length;
    payload.attachmentSha256 = validated.sha256Hex;
  }

  await setDoc(docRef, payload);

  try {
    if (validated) {
      for (let idx = 0; idx < encodedChunks.length; idx++) {
        await setDoc(doc(db, 'courses', docRef.id, 'chunks', String(idx)), {
          chunkIndex: idx,
          data: encodedChunks[idx],
          createdAt: serverTimestamp()
        });
      }
      await updateDoc(docRef, {
        published: true,
        updatedAt: serverTimestamp()
      });
    }
  } catch (err) {
    await deleteCourse(db, docRef.id).catch(() => {});
    throw err;
  }

  await incrementDailyCounter(db, uid, false);
  await sendNotification(db, auth, {
    title: tRes.value,
    body: validated ? `${instructorName} uploaded ${validated.originalName}.` : `${instructorName} published new course material.`,
    category: 'COURSE',
    targetUid: 'ALL',
    targetDepartmentId: payload.departmentId || null,
    targetDepartmentName: payload.departmentName || null,
    targetYear: payload.academicYear,
    targetSection: payload.sectionName || null,
    targetRoute: 'COURSES',
    targetEntityId: docRef.id
  });
}

export async function updateCourseDetails(
  db,
  { courseId, title, description, departmentId, departmentName, academicYear, sectionName, videoUrl, videoTitle }
) {
  if (!isValidId(courseId)) throw new UserValidationError('Invalid course ID.');
  assertCleanText(`${title} ${description} ${videoTitle || ''}`);
  const tRes = validateBoundedText(title, 'Course title', 3, 100);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const dRes = validateBoundedText(description, 'Description', 1, 600);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);
  const vRes = validateOptionalHttpsUrl(videoUrl);
  if (!vRes.valid) throw new UserValidationError(vRes.reason);

  const updates = {
    title: tRes.value,
    description: dRes.value,
    departmentId: departmentId && isValidId(departmentId) ? departmentId : deleteField(),
    departmentName:
      departmentName && sanitizeText(departmentName).length >= 2
        ? sanitizeText(departmentName).slice(0, 80)
        : deleteField(),
    academicYear: sanitizeText(academicYear || '').slice(0, 40) || 'ALL',
    sectionName: sectionName && sanitizeText(sectionName) ? sanitizeText(sectionName).slice(0, 40) : deleteField(),
    videoUrl: vRes.value ? vRes.value : deleteField(),
    videoTitle: videoTitle && sanitizeText(videoTitle) ? sanitizeText(videoTitle).slice(0, 120) : deleteField(),
    updatedAt: serverTimestamp()
  };

  await updateDoc(doc(db, 'courses', courseId), updates);
  await invalidateCourseCache(courseId).catch(() => {});
}

export async function deleteCourse(db, courseId) {
  if (!isValidId(courseId)) throw new UserValidationError('Invalid course ID.');
  try {
    const chunksSnap = await getDocs(collection(db, 'courses', courseId, 'chunks'));
    await Promise.all(chunksSnap.docs.map((d) => deleteDoc(d.ref)));
  } catch {
    // Proceed deleting course document
  }
  await deleteDoc(doc(db, 'courses', courseId));
  await invalidateCourseCache(courseId).catch(() => {});
}

export async function downloadCourseAttachmentBytes(db, course) {
  if (!course?.hasAttachment || !course?.chunkCount || !course?.attachmentSha256) {
    throw new UserValidationError('This course does not have a downloadable attachment.');
  }
  const expectedSha = String(course.attachmentSha256).toLowerCase();
  const cachedBytes = await getCachedCourseBytes(course.id, expectedSha).catch(() => null);
  if (cachedBytes instanceof Uint8Array && cachedBytes.byteLength > 0) {
    const cachedSha = await sha256Hex(cachedBytes);
    if (cachedSha.toLowerCase() === expectedSha) {
      return {
        bytes: cachedBytes,
        base64: uint8ToBase64(cachedBytes),
        fileName: course.attachmentName || 'material.pdf',
        mimeType: course.attachmentMimeType || 'application/pdf',
        fromCache: true
      };
    }
  }

  const chunkSnap = await getDocs(collection(db, 'courses', course.id, 'chunks'));
  recordRead('courses_chunks', chunkSnap.size || 1, Boolean(chunkSnap.metadata?.fromCache));
  const ordered = chunkSnap.docs
    .map((d) => ({
      idx: typeof d.data().chunkIndex === 'number' ? d.data().chunkIndex : Number(d.id),
      data: d.data().data
    }))
    .filter((c) => !Number.isNaN(c.idx) && typeof c.data === 'string')
    .sort((a, b) => a.idx - b.idx);

  if (ordered.length < course.chunkCount) {
    throw new Error('Attachment chunks are incomplete.');
  }

  const parts = ordered.map((c) => base64ToUint8(c.data));
  const totalLen = parts.reduce((acc, p) => acc + p.length, 0);
  const combined = new Uint8Array(totalLen);
  let pos = 0;
  for (const p of parts) {
    combined.set(p, pos);
    pos += p.length;
  }

  const actualSha = await sha256Hex(combined);
  if (actualSha.toLowerCase() !== expectedSha) {
    throw new Error('File integrity check (SHA-256) failed.');
  }

  await putCachedCourseBytes(course.id, expectedSha, combined).catch(() => {});

  return {
    bytes: combined,
    base64: uint8ToBase64(combined),
    fileName: course.attachmentName || 'material.pdf',
    mimeType: course.attachmentMimeType || 'application/pdf'
  };
}

// --- Departments ---

export async function saveDepartment(db, auth, { existingDeptId, name, years }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${name} ${(years || []).join(' ')}`);
  const nRes = validateBoundedText(name, 'Department name', 2, 80);
  if (!nRes.valid) throw new UserValidationError(nRes.reason);

  const cleanYears = Array.from(
    new Set(
      (years || [])
        .map((y) => sanitizeText(y).slice(0, 40))
        .filter(Boolean)
    )
  ).slice(0, 12);

  if (cleanYears.length === 0) {
    throw new UserValidationError('Provide at least 1 study year or level.');
  }

  const deptId = existingDeptId && isValidId(existingDeptId) ? existingDeptId : makeShortId('dept');
  if (existingDeptId) {
    await updateDoc(doc(db, 'departments', deptId), {
      name: nRes.value,
      years: cleanYears,
      updatedAt: serverTimestamp()
    });
  } else {
    await setDoc(doc(db, 'departments', deptId), {
      name: nRes.value,
      years: cleanYears,
      createdBy: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  await logAuditEvent(
    db,
    auth,
    'DEPARTMENT_UPDATED',
    'INFO',
    `departments/${deptId}`,
    `${existingDeptId ? 'Updated' : 'Created'} department '${nRes.value}' (${cleanYears.length} levels).`
  );
  removeLocalCacheKey(DEPARTMENTS_CACHE_KEY);
  emitRefCacheUpdated('departments');
}

export async function deleteDepartment(db, auth, deptId) {
  if (!isValidId(deptId)) throw new UserValidationError('Invalid department ID.');
  await deleteDoc(doc(db, 'departments', deptId));
  await logAuditEvent(db, auth, 'DEPARTMENT_UPDATED', 'INFO', `departments/${deptId}`, 'Deleted academic department.');
  removeLocalCacheKey(DEPARTMENTS_CACHE_KEY);
  emitRefCacheUpdated('departments');
}

// --- Managed Academic Sections (SUPER_ADMIN CRUD) ---

async function fetchAcademicSectionsOneShot(db, forceServer = false) {
  if (!forceServer) {
    const cached = readTtlJson(SECTIONS_CACHE_KEY, SETTINGS_CACHE_TTL_MS);
    if (Array.isArray(cached)) return cached;
  }
  const snap = await getDocs(query(collection(db, 'academic_sections'), limit(80)));
  recordRead('academic_sections', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort(
      (a, b) =>
        (Number(a.orderIndex) || 0) - (Number(b.orderIndex) || 0) ||
        String(a.name || '').localeCompare(String(b.name || ''))
    );
  writeTtlJson(SECTIONS_CACHE_KEY, list);
  return list;
}

export function subscribeAcademicSections(db, onData, onError) {
  let active = true;
  fetchAcademicSectionsOneShot(db, false)
    .then((list) => {
      if (active) onData(list);
    })
    .catch((err) => onError?.(err));
  const onRefUpdate = (ev) => {
    const target = ev?.detail?.target;
    if (target !== 'academic_sections' && target !== 'all') return;
    fetchAcademicSectionsOneShot(db, true)
      .then((list) => {
        if (active) onData(list);
      })
      .catch((err) => onError?.(err));
  };
  if (typeof window !== 'undefined') {
    window.addEventListener('unicore:ref-updated', onRefUpdate);
  }
  return () => {
    active = false;
    if (typeof window !== 'undefined') {
      window.removeEventListener('unicore:ref-updated', onRefUpdate);
    }
  };
}

export async function upsertAcademicSection(
  db,
  auth,
  { existingSectionId = null, name, departmentId = null, departmentName = null, academicYear = null, orderIndex = 0 }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${name} ${departmentName || ''} ${academicYear || ''}`);
  const nRes = validateBoundedText(name, 'Section name', 1, 40);
  if (!nRes.valid) throw new UserValidationError(nRes.reason);

  const sectionKey = normalizeSectionKey(nRes.value);
  const safeOrder = Math.max(0, Math.min(500, Math.trunc(Number(orderIndex) || 0)));
  const cleanDeptId = departmentId && isValidId(departmentId) ? departmentId : '';
  const cleanDeptName = departmentName ? sanitizeText(departmentName).slice(0, 80) : '';
  const cleanYear = academicYear ? sanitizeText(academicYear).slice(0, 40) : '';

  if (existingSectionId && isValidId(existingSectionId)) {
    const updates = {
      name: nRes.value,
      sectionKey,
      departmentId: cleanDeptId ? cleanDeptId : deleteField(),
      departmentName: cleanDeptName ? cleanDeptName : deleteField(),
      academicYear: cleanYear ? cleanYear : deleteField(),
      orderIndex: safeOrder,
      updatedBy: uid,
      updatedAt: serverTimestamp()
    };
    await updateDoc(doc(db, 'academic_sections', existingSectionId), updates);
    await logAuditEvent(
      db,
      auth,
      'SECTION_UPDATED',
      'INFO',
      `academic_sections/${existingSectionId}`,
      `Updated managed section '${nRes.value}' (${sectionKey}).`
    );
    removeLocalCacheKey(SECTIONS_CACHE_KEY);
    emitRefCacheUpdated('academic_sections');
    return existingSectionId;
  }

  const sectionId = makeShortId('sec');
  const payload = {
    name: nRes.value,
    sectionKey,
    orderIndex: safeOrder,
    createdBy: uid,
    updatedBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (cleanDeptId) payload.departmentId = cleanDeptId;
  if (cleanDeptName) payload.departmentName = cleanDeptName;
  if (cleanYear) payload.academicYear = cleanYear;

  await setDoc(doc(db, 'academic_sections', sectionId), payload);
  await logAuditEvent(
    db,
    auth,
    'SECTION_UPDATED',
    'INFO',
    `academic_sections/${sectionId}`,
    `Created managed section '${nRes.value}' (${sectionKey}).`
  );
  removeLocalCacheKey(SECTIONS_CACHE_KEY);
  emitRefCacheUpdated('academic_sections');
  return sectionId;
}

export async function deleteAcademicSection(db, auth, sectionId) {
  if (!isValidId(sectionId)) throw new UserValidationError('Invalid section ID.');
  await deleteDoc(doc(db, 'academic_sections', sectionId));
  await logAuditEvent(
    db,
    auth,
    'SECTION_UPDATED',
    'INFO',
    `academic_sections/${sectionId}`,
    'Deleted managed academic section.'
  );
  removeLocalCacheKey(SECTIONS_CACHE_KEY);
  emitRefCacheUpdated('academic_sections');
}

// --- Drive Folders ---

export async function linkDriveFolder(
  db,
  auth,
  { title, folderUrl, departmentId, departmentName, academicYear, sectionName = null }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(title);
  const tRes = validateBoundedText(title, 'Storage source title', 2, 100);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const dRes = extractGoogleDriveFolder(folderUrl);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);

  let addedByName = sanitizeText(auth.currentUser?.displayName || 'Admin').slice(0, 60);
  if (addedByName.length < 2) addedByName = 'Admin';

  const cleanSection = sanitizeText(sectionName || '').slice(0, 40);
  const payload = {
    folderId: dRes.folderId,
    title: tRes.value,
    folderUrl: dRes.canonicalUrl,
    addedBy: uid,
    addedByName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 2) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }
  payload.academicYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  if (cleanSection) payload.sectionName = cleanSection;

  await setDoc(doc(db, 'drive_folders', dRes.folderId), payload);
  await logAuditEvent(
    db,
    auth,
    'DRIVE_FOLDER_LINKED',
    'INFO',
    `drive_folders/${dRes.folderId}`,
    `Configured study files storage source '${tRes.value}'.`
  );
  await sendNotification(db, auth, {
    title: tRes.value,
    body: `${addedByName} added new study materials to ${tRes.value}.`,
    category: 'COURSE',
    targetUid: 'ALL',
    targetDepartmentId: payload.departmentId || null,
    targetDepartmentName: payload.departmentName || null,
    targetYear: payload.academicYear,
    targetSection: payload.sectionName || null
  });
}

export async function updateDriveFolder(
  db,
  auth,
  { existingFolderId, title, folderUrl, departmentId, departmentName, academicYear, sectionName = null }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(title);
  const tRes = validateBoundedText(title, 'Storage source title', 2, 100);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const dRes = extractGoogleDriveFolder(folderUrl);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);

  const cleanYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  const cleanSection = sanitizeText(sectionName || '').slice(0, 40);

  if (dRes.folderId === existingFolderId) {
    const updates = {
      title: tRes.value,
      folderUrl: dRes.canonicalUrl,
      departmentId: departmentId && isValidId(departmentId) ? departmentId : deleteField(),
      departmentName:
        departmentName && sanitizeText(departmentName).length >= 2
          ? sanitizeText(departmentName).slice(0, 80)
          : deleteField(),
      academicYear: cleanYear,
      sectionName: cleanSection ? cleanSection : deleteField(),
      updatedAt: serverTimestamp()
    };
    await updateDoc(doc(db, 'drive_folders', existingFolderId), updates);
    await logAuditEvent(
      db,
      auth,
      'DRIVE_FOLDER_LINKED',
      'INFO',
      `drive_folders/${existingFolderId}`,
      `Super Admin updated storage source '${tRes.value}'.`
    );
  } else {
    let addedByName = sanitizeText(auth.currentUser?.displayName || 'Super Admin').slice(0, 60);
    if (addedByName.length < 2) addedByName = 'Super Admin';
    const payload = {
      folderId: dRes.folderId,
      title: tRes.value,
      folderUrl: dRes.canonicalUrl,
      academicYear: cleanYear,
      addedBy: uid,
      addedByName,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
    if (departmentName && sanitizeText(departmentName).length >= 2) {
      payload.departmentName = sanitizeText(departmentName).slice(0, 80);
    }
    if (cleanSection) payload.sectionName = cleanSection;
    await setDoc(doc(db, 'drive_folders', dRes.folderId), payload);
    if (existingFolderId) {
      await deleteDoc(doc(db, 'drive_folders', existingFolderId)).catch(() => {});
    }
    await logAuditEvent(
      db,
      auth,
      'DRIVE_FOLDER_LINKED',
      'INFO',
      `drive_folders/${dRes.folderId}`,
      `Super Admin replaced storage source '${existingFolderId}' with '${tRes.value}'.`
    );
  }
}

export async function unlinkDriveFolder(db, folderId, auth = null) {
  if (!isValidId(folderId)) throw new UserValidationError('Invalid folder ID.');
  await deleteDoc(doc(db, 'drive_folders', folderId));
  if (auth) {
    await logAuditEvent(
      db,
      auth,
      'DRIVE_FOLDER_LINKED',
      'INFO',
      `drive_folders/${folderId}`,
      `Super Admin removed storage source ${folderId}.`
    );
  }
}

// --- Quizzes ---

export async function createQuizWithAnswerKey(
  db,
  auth,
  {
    courseId,
    title,
    durationMinutes,
    startAtMillis = 0,
    endAtMillis = 0,
    imageFile = null,
    prompts,
    optionBlocks,
    correctIndices,
    departmentId = null,
    departmentName = null,
    academicYear = null,
    sectionName = null
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!isValidId(courseId)) throw new UserValidationError('Select a valid course first.');
  assertCleanText(title);
  const tRes = validateBoundedText(title, 'Quiz title', 3, 100);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);

  const cleanPrompts = [];
  for (const p of prompts || []) {
    assertCleanText(p);
    const r = validateBoundedText(p, 'Question', 3, 250);
    if (!r.valid) throw new UserValidationError(r.reason);
    cleanPrompts.push(r.value);
  }
  if (cleanPrompts.length === 0 || cleanPrompts.length !== optionBlocks.length || cleanPrompts.length !== correctIndices.length) {
    throw new UserValidationError('Provide at least 1 complete question.');
  }

  const cleanOptionBlocks = optionBlocks.map((block) => {
    assertCleanText(block);
    const opts = String(block)
      .split('|')
      .map((s) => sanitizeText(s).slice(0, 80))
      .filter(Boolean);
    if (opts.length < 2) throw new UserValidationError('Each question needs at least 2 options.');
    if (opts.length > 6) throw new UserValidationError('Maximum 6 options per question.');
    return opts.join('|');
  });

  const safeCorrect = correctIndices.map((idx, i) => {
    const count = cleanOptionBlocks[i].split('|').length;
    return Math.max(0, Math.min(Number(idx) || 0, count - 1));
  });

  const startMs = Math.max(0, Number(startAtMillis) || 0);
  const endMs = Math.max(0, Number(endAtMillis) || 0);
  if (startMs > 0 && endMs > 0 && endMs <= startMs) {
    throw new UserValidationError('Quiz closing time must be after opening time.');
  }

  let imgMeta = null;
  const imgChunks = [];
  if (imageFile) {
    const compressed = await compressImageFileToBase64(imageFile, 1_500_000, 1400);
    const chunkLen = 450_000;
    for (let pos = 0; pos < compressed.base64.length; pos += chunkLen) {
      imgChunks.push(compressed.base64.slice(pos, pos + chunkLen));
    }
    if (imgChunks.length > 4) {
      throw new UserValidationError('Quiz image exceeds maximum chunk size.');
    }
    imgMeta = compressed;
  }

  const mins = Math.max(1, Math.min(180, Number(durationMinutes) || 15));
  const quizRef = doc(collection(db, 'quizzes'));
  const cleanYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  const archiveMeta = archiveMonthMeta(startMs > 0 ? startMs : Date.now());

  const payload = {
    courseId,
    academicYear: cleanYear,
    title: tRes.value,
    durationMinutes: mins,
    questionPrompts: cleanPrompts,
    optionBlocks: cleanOptionBlocks,
    archiveMonthKey: archiveMeta.key,
    archiveMonthLabel: archiveMeta.label,
    hasImage: Boolean(imgMeta),
    published: !imgMeta,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 1) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }
  if (sectionName && sanitizeText(sectionName)) {
    payload.sectionName = sanitizeText(sectionName).slice(0, 40);
  }
  if (startMs > 0) payload.startAtMillis = startMs;
  if (endMs > 0) payload.endAtMillis = endMs;
  if (imgMeta) {
    payload.imageName = imgMeta.fileName;
    payload.imageMimeType = imgMeta.mimeType;
    payload.chunkCount = imgChunks.length;
  }

  await setDoc(quizRef, payload);

  try {
    if (imgMeta) {
      for (let i = 0; i < imgChunks.length; i++) {
        await setDoc(doc(db, 'quizzes', quizRef.id, 'assets', String(i)), {
          chunkIndex: i,
          data: imgChunks[i],
          createdAt: serverTimestamp()
        });
      }
      await updateDoc(quizRef, { published: true, updatedAt: serverTimestamp() });
    }

    await setDoc(doc(db, 'quizzes', quizRef.id, 'private', 'answer_key'), {
      quizId: quizRef.id,
      correctIndices: safeCorrect,
      passingScore: 70,
      updatedBy: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } catch (err) {
    await deleteQuiz(db, quizRef.id).catch(() => {});
    throw err;
  }

  await incrementDailyCounter(db, uid, false);
  await sendNotification(db, auth, {
    title: tRes.value,
    body: `New ${cleanPrompts.length}-question quiz published (${mins} min).`,
    category: 'QUIZ',
    targetUid: 'ALL',
    targetDepartmentId: payload.departmentId || null,
    targetDepartmentName: payload.departmentName || null,
    targetYear: payload.academicYear,
    targetSection: payload.sectionName || null,
    targetRoute: 'CHALLENGES',
    targetEntityId: quizRef.id
  });
}

export async function fetchQuizAnswerKeyForReview(db, quizId) {
  if (!isValidId(quizId)) throw new UserValidationError('Invalid quiz ID.');
  const snap = await getDoc(doc(db, 'quizzes', quizId, 'private', 'answer_key'));
  recordRead('quiz_answer_key', snap.exists() ? 1 : 0, Boolean(snap.metadata?.fromCache));
  if (!snap.exists()) return null;
  const data = snap.data() || {};
  return {
    quizId,
    correctIndices: Array.isArray(data.correctIndices) ? data.correctIndices.map((n) => Number(n) || 0) : []
  };
}

export async function loadQuizImageDataUrl(db, quiz) {
  if (!quiz?.hasImage || !quiz?.chunkCount) return null;
  const versionTag = String(quiz.updatedAt?.toMillis?.() || quiz.chunkCount || 'v1');
  const cached = await getCachedQuizImage(quiz.id, versionTag).catch(() => null);
  if (cached) return cached;

  const snap = await getDocs(collection(db, 'quizzes', quiz.id, 'assets'));
  recordRead('quizzes_assets', snap.size || 1, Boolean(snap.metadata?.fromCache));
  const ordered = snap.docs
    .map((d) => ({ idx: Number(d.data().chunkIndex ?? d.id), data: d.data().data }))
    .filter((x) => !Number.isNaN(x.idx) && typeof x.data === 'string')
    .sort((a, b) => a.idx - b.idx);
  if (ordered.length === 0) return null;
  const base64 = ordered.map((x) => x.data).join('');
  const dataUrl = `data:${quiz.imageMimeType || 'image/jpeg'};base64,${base64}`;
  await putCachedQuizImage(quiz.id, versionTag, dataUrl).catch(() => {});
  return dataUrl;
}

export async function deleteQuiz(db, quizId) {
  if (!isValidId(quizId)) throw new UserValidationError('Invalid quiz ID.');
  try {
    await deleteDoc(doc(db, 'quizzes', quizId, 'private', 'answer_key'));
  } catch {
    // Ignore if already absent
  }
  try {
    const assetsSnap = await getDocs(collection(db, 'quizzes', quizId, 'assets'));
    await Promise.all(assetsSnap.docs.map((d) => deleteDoc(d.ref)));
  } catch {
    // Ignore
  }
  await deleteDoc(doc(db, 'quizzes', quizId));
  await invalidateQuizCache(quizId).catch(() => {});
}

export async function submitQuizAttempt(db, auth, { quiz, selectedIndices }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!isValidId(quiz?.id)) throw new UserValidationError('Invalid quiz ID.');
  if (!Array.isArray(selectedIndices) || selectedIndices.length === 0) {
    throw new UserValidationError('Please answer the quiz questions before submitting.');
  }
  const expectedCount = Array.isArray(quiz?.questionPrompts) ? quiz.questionPrompts.length : 0;
  if (expectedCount > 0 && selectedIndices.length !== expectedCount) {
    throw new UserValidationError('Quiz answer count does not match the quiz questions.');
  }
  const cleanSelectedIndices = selectedIndices.map((n) => {
    const num = Number(n);
    return Number.isFinite(num) && num >= 0 ? Math.trunc(num) : 0;
  });
  const attemptId = `${uid}_${quiz.id}`;
  let studentName = sanitizeText(auth.currentUser?.displayName || 'Student').slice(0, 60);
  if (studentName.length < 2) studentName = 'Student';
  const fallbackArchive = archiveMonthMeta(Date.now());
  const archiveKey =
    typeof quiz?.archiveMonthKey === 'string' && quiz.archiveMonthKey.length >= 4
      ? quiz.archiveMonthKey.slice(0, 16)
      : fallbackArchive.key;
  const archiveLabel =
    typeof quiz?.archiveMonthLabel === 'string' && quiz.archiveMonthLabel.length >= 2
      ? quiz.archiveMonthLabel.slice(0, 40)
      : fallbackArchive.label;

  await setDoc(doc(db, 'quiz_attempts', attemptId), {
    userId: uid,
    studentName,
    quizId: quiz.id,
    quizTitle: sanitizeText(quiz.title || 'Quiz').slice(0, 100) || 'Quiz',
    selectedIndices: cleanSelectedIndices,
    archiveMonthKey: archiveKey,
    archiveMonthLabel: archiveLabel,
    status: 'SUBMITTED',
    score: 0,
    graded: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'QUIZ_SUBMITTED',
    'INFO',
    `quiz_attempts/${attemptId}`,
    `Student submitted quiz '${quiz.title}' for verification.`
  );
  await updateDoc(doc(db, 'users', uid), {
    lastActiveAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  }).catch(() => {});
  await incrementDailyCounter(db, uid, false);
}

export async function cancelQuizForViolation(db, auth, { quiz, selectedIndices, reason }) {
  const uid = auth.currentUser?.uid;
  if (!uid || !isValidId(quiz?.id)) return;
  const attemptId = `${uid}_${quiz.id}`;
  let studentName = sanitizeText(auth.currentUser?.displayName || 'Student').slice(0, 60);
  if (studentName.length < 2) studentName = 'Student';
  const cleanReason = sanitizeText(reason || 'Left the application during an active quiz.').slice(0, 200);
  const safeIndices =
    Array.isArray(selectedIndices) && selectedIndices.length > 0
      ? selectedIndices.map((n) => Math.max(0, Math.trunc(Number(n) || 0)))
      : [0];

  await setDoc(doc(db, 'quiz_attempts', attemptId), {
    userId: uid,
    studentName,
    quizId: quiz.id,
    quizTitle: String(quiz.title || 'Quiz').slice(0, 100),
    selectedIndices: safeIndices,
    status: 'CANCELLED_VIOLATION',
    score: 0,
    graded: true,
    cancellationReason: cleanReason.length >= 3 ? cleanReason : 'Left app during quiz',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'QUIZ_VIOLATION_CANCELLED',
    'HIGH',
    `quiz_attempts/${attemptId}`,
    `Quiz '${quiz.title}' cancelled for violation: ${cleanReason}`
  );
}

export async function resetCancelledAttemptAsSuperAdmin(db, auth, attempt) {
  await deleteDoc(doc(db, 'quiz_attempts', attempt.id));
  await logAuditEvent(
    db,
    auth,
    'QUIZ_VIOLATION_CANCELLED',
    'INFO',
    `quiz_attempts/${attempt.id}`,
    `Super Admin unlocked cancelled attempt for ${attempt.studentName}.`
  );
}

export async function gradeQuizAttemptAsAdmin(db, auth, attempt) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const keySnap = await getDoc(doc(db, 'quizzes', attempt.quizId, 'private', 'answer_key'));
  if (!keySnap.exists()) throw new UserValidationError('Protected answer key not found.');

  const correctIndices = keySnap.data()?.correctIndices || [];
  const total = Math.max(1, correctIndices.length);
  let correctCount = 0;
  for (let i = 0; i < total; i++) {
    if (Number(attempt.selectedIndices?.[i]) === Number(correctIndices[i])) {
      correctCount++;
    }
  }
  const computedScore = Math.max(0, Math.min(100, Math.round((correctCount * 100) / total)));

  await updateDoc(doc(db, 'quiz_attempts', attempt.id), {
    score: computedScore,
    graded: true,
    status: 'GRADED',
    gradedBy: uid,
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'GRADE_FINALIZED',
    'INFO',
    `quiz_attempts/${attempt.id}`,
    `Admin finalized grade (${computedScore}%) for student attempt.`
  );
  await sendNotification(db, auth, {
    title: attempt.quizTitle,
    body: `Your quiz result is out: ${computedScore}%.`,
    category: 'GRADE',
    targetUid: attempt.userId,
    targetRoute: 'CHALLENGES',
    targetEntityId: attempt.quizId
  });
  return computedScore;
}

// --- Vault Files ---

export async function recordVerifiedVaultFile(db, auth, file) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const validated = await validateSelectedUploadFile(file);
  const fileRef = doc(collection(db, 'users', uid, 'files'));

  await setDoc(fileRef, {
    userId: uid,
    originalName: validated.originalName,
    storedName: validated.storedName,
    mimeType: validated.mimeType,
    sizeBytes: validated.sizeBytes,
    sha256Hex: validated.sha256Hex,
    status: 'VERIFIED',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'FILE_UPLOAD_VERIFIED',
    'INFO',
    `users/${uid}/files/${fileRef.id}`,
    `Sandboxed ${validated.mimeType} (${validated.sizeBytes}B) sha256=${validated.sha256Hex.slice(0, 12)}...`
  );

  return { fileId: fileRef.id, validated };
}

export async function deleteVerifiedVaultFile(db, auth, fileId) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!isValidId(fileId)) throw new UserValidationError('Invalid file ID.');
  await deleteDoc(doc(db, 'users', uid, 'files', fileId));
}

// --- Accounts, Invites, Support, Chat, Settings ---

export async function inviteAccountByEmail(
  db,
  auth,
  {
    rawEmail,
    rawNameHint,
    assignedRole,
    assignedDepartmentIds = [],
    assignedYears = [],
    assignedCourseIds = []
  }
) {
  const email = String(rawEmail || '').trim().toLowerCase();
  if (email.length < 3 || email.length > 120 || !EMAIL_REGEX.test(email)) {
    throw new UserValidationError('Enter a valid Google email address.');
  }
  const normalizedRole = normalizeUserRole(assignedRole);
  assertCleanText(rawNameHint);
  const nRes = validateBoundedText(rawNameHint, 'Name', 2, 60);
  if (!nRes.valid) throw new UserValidationError(nRes.reason);

  const cleanDepts = cleanScopeList(assignedDepartmentIds, 30);
  const cleanYears = cleanScopeList(assignedYears, 20);
  const cleanCourses = cleanScopeList(assignedCourseIds, 60);
  if (normalizedRole === 'DOCTOR' && cleanDepts.length + cleanYears.length + cleanCourses.length === 0) {
    throw new UserValidationError('Assign at least 1 department, academic year, or course for the Doctor.');
  }

  const uid = auth.currentUser?.uid;
  let inviterLabel = sanitizeText(auth.currentUser?.displayName || auth.currentUser?.email || uid).slice(0, 80);
  if (inviterLabel.length < 2) inviterLabel = 'Admin';

  const invitePayload = {
    email,
    displayNameHint: nRes.value,
    assignedRole: normalizedRole,
    invitedBy: uid,
    invitedByLabel: inviterLabel,
    status: 'PENDING',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (normalizedRole === 'DOCTOR') {
    invitePayload.assignedDepartmentIds = cleanDepts;
    invitePayload.assignedYears = cleanYears;
    invitePayload.assignedCourseIds = cleanCourses;
  }

  await setDoc(doc(db, 'role_invites', email), invitePayload);

  await logAuditEvent(
    db,
    auth,
    'ACCOUNT_INVITED',
    normalizedRole === 'SUPER_ADMIN' ? 'HIGH' : 'INFO',
    `role_invites/${email}`,
    `Pre-registered ${normalizedRole} account invite.`
  );
}

export async function revokeInvite(db, auth, emailKey) {
  await deleteDoc(doc(db, 'role_invites', emailKey));
  await logAuditEvent(db, auth, 'ROLE_CHANGED', 'INFO', `role_invites/${emailKey}`, 'Removed account invite.');
}

async function resolveUserEmailForPrivilege(db, cleanUid) {
  let piiEmail = `${cleanUid.slice(0, 12)}@unicore.edu`;
  try {
    const piiSnap = await getDoc(doc(db, 'users', cleanUid, 'private', 'pii'));
    const found = piiSnap.data()?.email;
    if (found && found.length >= 3 && found.length <= 120) piiEmail = found;
  } catch {
    // Fallback used
  }
  return piiEmail;
}

export async function promoteUserToAdmin(db, auth, targetUser) {
  const uid = auth.currentUser?.uid;
  const cleanUid = targetUser.userId;
  const piiEmail = await resolveUserEmailForPrivilege(db, cleanUid);

  await setDoc(doc(db, 'admins', cleanUid), {
    userId: cleanUid,
    email: piiEmail,
    grantedBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await updateDoc(doc(db, 'users', cleanUid), {
    role: 'ADMIN',
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'HIGH',
    `admins/${cleanUid}`,
    `Super Admin promoted ${targetUser.displayName} to ADMIN.`
  );
  await sendNotification(db, auth, {
    title: 'Admin Access Granted',
    body: 'Your UniCore account has been promoted to Admin.',
    category: 'ROLE',
    targetUid: cleanUid
  });
}

export async function promoteUserToSuperAdmin(db, auth, targetUser) {
  const cleanUid = targetUser.userId;
  const piiEmail = await resolveUserEmailForPrivilege(db, cleanUid);

  await setDoc(doc(db, 'super_admins', cleanUid), {
    userId: cleanUid,
    email: piiEmail,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await deleteDoc(doc(db, 'admins', cleanUid)).catch(() => {});

  await updateDoc(doc(db, 'users', cleanUid), {
    role: 'SUPER_ADMIN',
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'CRITICAL',
    `super_admins/${cleanUid}`,
    `Super Admin promoted ${targetUser.displayName} to SUPER_ADMIN.`
  );
  await sendNotification(db, auth, {
    title: 'Super Admin Access Granted',
    body: 'Your UniCore account has been promoted to Super Admin.',
    category: 'ROLE',
    targetUid: cleanUid
  });
}

export async function demoteSuperAdminToAdmin(db, auth, targetUid) {
  const uid = auth.currentUser?.uid;
  if (targetUid === uid) {
    throw new UserValidationError('You cannot demote your own Super Admin account.');
  }
  const piiEmail = await resolveUserEmailForPrivilege(db, targetUid);
  await deleteDoc(doc(db, 'super_admins', targetUid));
  await setDoc(doc(db, 'admins', targetUid), {
    userId: targetUid,
    email: piiEmail,
    grantedBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  await updateDoc(doc(db, 'users', targetUid), {
    role: 'ADMIN',
    updatedAt: serverTimestamp()
  }).catch(() => {});

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'HIGH',
    `super_admins/${targetUid}`,
    `Super Admin changed role of ${targetUid} to ADMIN.`
  );
  await sendNotification(db, auth, {
    title: 'Role Updated',
    body: 'Your UniCore role has been updated to Admin.',
    category: 'ROLE',
    targetUid
  });
}

export async function demoteAdminToStudent(db, auth, targetUid) {
  await deleteDoc(doc(db, 'admins', targetUid));
  await updateDoc(doc(db, 'users', targetUid), {
    role: 'STUDENT',
    updatedAt: serverTimestamp()
  }).catch(() => {});

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'HIGH',
    `admins/${targetUid}`,
    `Super Admin changed role of ${targetUid} to STUDENT.`
  );
  await sendNotification(db, auth, {
    title: 'Role Updated',
    body: 'Your UniCore role has been updated to Student.',
    category: 'ROLE',
    targetUid
  });
}

async function upsertDoctorMarkerDoc(db, cleanUid, uid, piiEmail, cleanDepts, cleanYears, cleanCourses) {
  const doctorRef = doc(db, 'doctors', cleanUid);
  const existingSnap = await getDoc(doctorRef).catch(() => null);
  if (existingSnap && existingSnap.exists()) {
    await updateDoc(doctorRef, {
      grantedBy: uid,
      assignedDepartmentIds: cleanDepts,
      assignedYears: cleanYears,
      assignedCourseIds: cleanCourses,
      updatedAt: serverTimestamp()
    });
  } else {
    await setDoc(doctorRef, {
      userId: cleanUid,
      email: piiEmail,
      grantedBy: uid,
      assignedDepartmentIds: cleanDepts,
      assignedYears: cleanYears,
      assignedCourseIds: cleanCourses,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export async function promoteUserToDoctor(
  db,
  auth,
  targetUser,
  { assignedDepartmentIds = [], assignedYears = [], assignedCourseIds = [] } = {}
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const cleanDepts = cleanScopeList(assignedDepartmentIds, 30);
  const cleanYears = cleanScopeList(assignedYears, 20);
  const cleanCourses = cleanScopeList(assignedCourseIds, 60);
  if (cleanDepts.length + cleanYears.length + cleanCourses.length === 0) {
    throw new UserValidationError('Assign at least 1 department, academic year, or course for the Doctor.');
  }

  const cleanUid = targetUser.userId;
  const piiEmail = await resolveUserEmailForPrivilege(db, cleanUid);
  await upsertDoctorMarkerDoc(db, cleanUid, uid, piiEmail, cleanDepts, cleanYears, cleanCourses);

  await updateDoc(doc(db, 'users', cleanUid), {
    role: 'DOCTOR',
    assignedDepartmentIds: cleanDepts,
    assignedYears: cleanYears,
    assignedCourseIds: cleanCourses,
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'HIGH',
    `doctors/${cleanUid}`,
    `Promoted ${targetUser.displayName} to DOCTOR.`
  );
  await sendNotification(db, auth, {
    title: 'Doctor Access Granted',
    body: 'Your UniCore account has been assigned Doctor teaching privileges.',
    category: 'ROLE',
    targetUid: cleanUid
  });
}

export async function updateDoctorScope(
  db,
  auth,
  targetUser,
  { assignedDepartmentIds = [], assignedYears = [], assignedCourseIds = [] } = {}
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const cleanDepts = cleanScopeList(assignedDepartmentIds, 30);
  const cleanYears = cleanScopeList(assignedYears, 20);
  const cleanCourses = cleanScopeList(assignedCourseIds, 60);
  if (cleanDepts.length + cleanYears.length + cleanCourses.length === 0) {
    throw new UserValidationError('Assign at least 1 department, academic year, or course for the Doctor.');
  }

  const cleanUid = targetUser.userId;
  const piiEmail = await resolveUserEmailForPrivilege(db, cleanUid);
  await upsertDoctorMarkerDoc(db, cleanUid, uid, piiEmail, cleanDepts, cleanYears, cleanCourses);

  await updateDoc(doc(db, 'users', cleanUid), {
    role: 'DOCTOR',
    assignedDepartmentIds: cleanDepts,
    assignedYears: cleanYears,
    assignedCourseIds: cleanCourses,
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'INFO',
    `doctors/${cleanUid}`,
    `Updated teaching scope for Doctor ${targetUser.displayName}.`
  );
}

export async function demoteDoctorToStudent(db, auth, targetUid) {
  await deleteDoc(doc(db, 'doctors', targetUid)).catch(() => {});
  await updateDoc(doc(db, 'users', targetUid), {
    role: 'STUDENT',
    assignedDepartmentIds: [],
    assignedYears: [],
    assignedCourseIds: [],
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'ROLE_CHANGED',
    'HIGH',
    `doctors/${targetUid}`,
    `Changed Doctor role of ${targetUid} back to STUDENT.`
  );
  await sendNotification(db, auth, {
    title: 'Role Updated',
    body: 'Your UniCore role has been updated to Student.',
    category: 'ROLE',
    targetUid
  });
}

export async function setUserAccountDisabled(db, auth, targetUser, disabled) {
  const actorUid = auth.currentUser?.uid;
  if (targetUser.userId === actorUid) {
    throw new UserValidationError('You cannot disable your own Super Admin account.');
  }
  await updateDoc(doc(db, 'users', targetUser.userId), {
    accountDisabled: Boolean(disabled),
    updatedAt: serverTimestamp()
  });
  await logAuditEvent(
    db,
    auth,
    'ACCOUNT_STATUS_CHANGED',
    disabled ? 'HIGH' : 'INFO',
    `users/${targetUser.userId}`,
    `Super Admin ${disabled ? 'disabled' : 're-enabled'} account ${targetUser.displayName}.`
  );
}

export async function setUserTimedBan(db, auth, targetUser, durationMinutes, reason) {
  const actorUid = auth.currentUser?.uid;
  if (targetUser.userId === actorUid) {
    throw new UserValidationError('You cannot ban your own account.');
  }
  assertCleanText(reason || '');
  const cleanReason = sanitizeText(reason || '').slice(0, 200);
  const mins = Math.max(0, Number(durationMinutes) || 0);
  const banUntilMillis = mins > 0 ? Date.now() + mins * 60_000 : 0;

  await updateDoc(doc(db, 'users', targetUser.userId), {
    banUntilMillis,
    banReason: mins > 0 ? (cleanReason || 'مخالفة قواعد الاستخدام') : '',
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'ACCOUNT_BANNED',
    mins > 0 ? 'HIGH' : 'INFO',
    `users/${targetUser.userId}`,
    mins > 0
      ? `Banned ${targetUser.displayName} for ${mins} minutes (${cleanReason || 'policy violation'}).`
      : `Lifted temporary ban for ${targetUser.displayName}.`
  );
}

export async function deleteUserAccountAsSuperAdmin(db, auth, targetUser) {
  const actorUid = auth.currentUser?.uid;
  if (!actorUid) throw new UserValidationError('Not authenticated.');
  const targetUid = targetUser?.userId || targetUser?.id;
  if (!isValidId(targetUid)) throw new UserValidationError('Invalid user ID.');
  if (targetUid === actorUid) {
    throw new UserValidationError('You cannot delete your own Super Admin account.');
  }

  await Promise.all([
    deleteDoc(doc(db, 'admins', targetUid)).catch(() => {}),
    deleteDoc(doc(db, 'doctors', targetUid)).catch(() => {}),
    deleteDoc(doc(db, 'super_admins', targetUid)).catch(() => {}),
    deleteDoc(doc(db, 'users', targetUid, 'private', 'pii')).catch(() => {})
  ]);
  await deleteDoc(doc(db, 'users', targetUid));

  await logAuditEvent(
    db,
    auth,
    'USER_DELETED',
    'CRITICAL',
    `users/${targetUid}`,
    `Super Admin permanently deleted account ${targetUser.displayName || targetUid}.`
  );
}

export async function sendSupportMessage(db, auth, { userRole, subject, body, imageFile = null }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${subject} ${body}`);
  const sRes = validateBoundedText(subject, 'Subject', 2, 100);
  if (!sRes.valid) throw new UserValidationError(sRes.reason);
  const bRes = validateBoundedText(body, 'Message', 2, 800);
  if (!bRes.valid) throw new UserValidationError(bRes.reason);

  const channel = userRole === 'ADMIN' ? 'ADMIN_TO_SUPER' : 'STUDENT_TO_ADMIN';
  const senderRole = userRole === 'ADMIN' ? 'ADMIN' : userRole === 'DOCTOR' ? 'DOCTOR' : 'STUDENT';
  let senderName = sanitizeText(auth.currentUser?.displayName || 'UniCore User').slice(0, 60);
  if (senderName.length < 2) senderName = 'User';

  let imgPayload = {};
  if (imageFile) {
    const compressed = await compressImageFileToBase64(imageFile, 640_000, 1280);
    imgPayload = {
      attachmentBase64: compressed.base64,
      attachmentMimeType: compressed.mimeType,
      attachmentName: compressed.fileName
    };
  }

  const msgId = makeShortId('msg');
  await setDoc(doc(db, 'support_messages', msgId), {
    channel,
    senderUid: uid,
    senderName,
    senderRole,
    subject: sRes.value,
    body: bRes.value,
    ...imgPayload,
    status: 'OPEN',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'SUPPORT_MESSAGE_SENT',
    'INFO',
    `support_messages/${msgId}`,
    `Support inquiry (${channel}): ${sRes.value}`
  );
}

export async function replyToSupportMessage(db, auth, { message, replyText, imageFile = null }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(replyText);
  const rRes = validateBoundedText(replyText, 'Reply', 1, 800);
  if (!rRes.valid) throw new UserValidationError(rRes.reason);

  let replierName = sanitizeText(auth.currentUser?.displayName || 'Administrator').slice(0, 60);
  if (replierName.length < 2) replierName = 'Admin';

  let imgPayload = {};
  if (imageFile) {
    const compressed = await compressImageFileToBase64(imageFile, 640_000, 1280);
    imgPayload = {
      replyAttachmentBase64: compressed.base64,
      replyAttachmentMimeType: compressed.mimeType,
      replyAttachmentName: compressed.fileName
    };
  }

  await updateDoc(doc(db, 'support_messages', message.id), {
    status: 'REPLIED',
    replyText: rRes.value,
    ...imgPayload,
    repliedByUid: uid,
    repliedByName: replierName,
    updatedAt: serverTimestamp()
  });

  await sendNotification(db, auth, {
    title: `Reply: ${message.subject}`,
    body: `${replierName} replied to your support message.`,
    category: 'ANNOUNCEMENT',
    targetUid: message.senderUid
  });
}

export async function deleteSupportMessage(db, auth, messageId) {
  if (!isValidId(messageId)) throw new UserValidationError('Invalid message ID.');
  await deleteDoc(doc(db, 'support_messages', messageId));
  await logAuditEvent(
    db,
    auth,
    'SUPPORT_MESSAGE_DELETED',
    'INFO',
    `support_messages/${messageId}`,
    'Super Admin deleted support message.'
  );
}

export async function deleteNotification(db, auth, notificationId) {
  if (!isValidId(notificationId)) throw new UserValidationError('Invalid notification ID.');
  await deleteDoc(doc(db, 'notifications', notificationId));
  await logAuditEvent(
    db,
    auth,
    'NOTIFICATION_DELETED',
    'INFO',
    `notifications/${notificationId}`,
    'Super Admin deleted notification.'
  );
}

// --- Student & Department Group Chat ---

export function buildChatRoomId(departmentId, yearIndex, sectionName = null) {
  if (!departmentId || yearIndex === null || yearIndex === undefined) return 'general';
  const cleanDept = String(departmentId)
    .trim()
    .replace(/[^a-zA-Z0-9_-]/g, '_')
    .slice(0, 36);
  const cleanSection = sanitizeText(sectionName || '').slice(0, 40);
  if (!cleanSection || cleanSection.toUpperCase() === 'ALL') {
    return `dept_${cleanDept}_y_${yearIndex}`;
  }
  const hex = Array.from(new TextEncoder().encode(cleanSection.toLowerCase()))
    .slice(0, 30)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
  return `dept_${cleanDept}_y_${yearIndex}_s_${hex}`.slice(0, 128);
}

export function subscribeChatMessages(
  db,
  roomId,
  scopeOrOnData,
  onDataOrOnError,
  maybeOnError
) {
  let scope = { isStaff: true, studentYear: '', studentSection: '' };
  let onData = scopeOrOnData;
  let onError = onDataOrOnError;
  if (typeof scopeOrOnData === 'object' && scopeOrOnData !== null) {
    scope = scopeOrOnData;
    onData = onDataOrOnError;
    onError = maybeOnError;
  }

  const isStaff = Boolean(scope.isStaff);
  const cleanYear = sanitizeText(scope.studentYear || '').slice(0, 40);
  const cleanSection = sanitizeText(scope.studentSection || '').slice(0, 40);

  if (!isStaff && (roomId === 'general' || !cleanYear || !cleanSection)) {
    onData([]);
    return () => {};
  }

  const q = isStaff
    ? query(
        collection(db, 'chat_rooms', roomId, 'messages'),
        orderBy('createdAt', 'desc'),
        limit(80)
      )
    : query(
        collection(db, 'chat_rooms', roomId, 'messages'),
        where('academicYear', '==', cleanYear),
        where('sectionName', '==', cleanSection),
        limit(80)
      );

  return trackedSnapshot(
    'chat_messages',
    q,
    (snap) => {
      const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      if (isStaff) {
        onData(list.reverse());
      } else {
        list.sort((a, b) => {
          const ta = a.createdAt?.toMillis?.() ?? Number.MAX_SAFE_INTEGER;
          const tb = b.createdAt?.toMillis?.() ?? Number.MAX_SAFE_INTEGER;
          return ta - tb;
        });
        onData(list.slice(-80));
      }
    },
    onError
  );
}

export async function sendChatMessage(
  db,
  auth,
  { roomId, departmentName = '', academicYear = '', sectionName = null, userRole, text, imageFile = null }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(text);
  const cleanText = sanitizeText(text || '').slice(0, 800);
  if (!cleanText && !imageFile) {
    throw new UserValidationError('Enter a message or attach an image.');
  }

  let senderName = sanitizeText(auth.currentUser?.displayName || 'UniCore User').slice(0, 60);
  if (senderName.length < 2) senderName = 'User';

  const payload = {
    roomId: isValidId(roomId) ? roomId : 'general',
    senderUid: uid,
    senderName,
    senderRole: ['STUDENT', 'DOCTOR', 'ADMIN', 'SUPER_ADMIN'].includes(userRole) ? userRole : 'STUDENT',
    text: cleanText,
    createdAt: serverTimestamp()
  };

  if (departmentName) payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  if (academicYear) payload.academicYear = sanitizeText(academicYear).slice(0, 40);
  const cleanSection = sanitizeText(sectionName || '').slice(0, 40);
  payload.sectionName = cleanSection && cleanSection.toUpperCase() !== 'ALL' ? cleanSection : 'ALL';

  if (imageFile) {
    const compressed = await compressImageFileToBase64(imageFile, 640_000, 1280);
    payload.attachmentBase64 = compressed.base64;
    payload.attachmentMimeType = compressed.mimeType;
    payload.attachmentName = compressed.fileName;
  }

  const msgId = makeShortId('chat');
  await setDoc(doc(db, 'chat_rooms', payload.roomId, 'messages', msgId), payload);
}

export async function deleteChatMessage(db, auth, roomId, messageId) {
  if (!isValidId(roomId) || !isValidId(messageId)) throw new UserValidationError('Invalid message ID.');
  await deleteDoc(doc(db, 'chat_rooms', roomId, 'messages', messageId));
  await logAuditEvent(
    db,
    auth,
    'CHAT_MESSAGE_DELETED',
    'INFO',
    `chat_rooms/${roomId}/messages/${messageId}`,
    'Deleted chat message.'
  );
}

export async function updateSystemSettingsAsSuperAdmin(
  db,
  auth,
  {
    dailyAiLimit,
    dailyWriteLimit,
    aiEnabled,
    zeroCostLockActive,
    tutorialVideoUrl = '',
    tutorialVideoTitle = '',
    scheduleImportUrl = '',
    pomodoroFocusMinutes = 25,
    pomodoroBreakMinutes = 5,
    showAttendanceInProgress = true,
    progressAttendanceWeight = 25,
    jitsiDomain = 'meet.jit.si',
    jitsiFallbackDomain = 'meet.ffmuc.net',
    footerDevelopedBy = '',
    footerPoweredBy = '',
    footerDirectedBy = '',
    creditsTypewriterEnabled = true,
    creditsPlacements = ['ALL']
  }
) {
  const uid = auth.currentUser?.uid;
  const aiCap = Math.max(1, Math.min(100, Number(dailyAiLimit) || 20));
  const writeCap = Math.max(10, Math.min(500, Number(dailyWriteLimit) || 100));
  const focusMin = Math.max(1, Math.min(180, Math.trunc(Number(pomodoroFocusMinutes) || 25)));
  const breakMin = Math.max(1, Math.min(60, Math.trunc(Number(pomodoroBreakMinutes) || 5)));
  const attWeight = Math.max(0, Math.min(60, Math.trunc(Number(progressAttendanceWeight ?? 25))));
  const tutUrlCheck = validateOptionalHttpsUrl(tutorialVideoUrl);
  if (!tutUrlCheck.valid) throw new UserValidationError(tutUrlCheck.reason);
  const schedUrlCheck = validateOptionalHttpsUrl(scheduleImportUrl);
  if (!schedUrlCheck.valid) throw new UserValidationError(schedUrlCheck.reason);
  const jPrimaryCheck = validateJitsiDomain(jitsiDomain, true);
  if (!jPrimaryCheck.valid) throw new UserValidationError(jPrimaryCheck.reason);
  const jFallbackCheck = validateJitsiDomain(jitsiFallbackDomain, true);
  if (!jFallbackCheck.valid) throw new UserValidationError(jFallbackCheck.reason);
  const resolvedJitsiPrimary = jPrimaryCheck.value || 'meet.jit.si';
  const resolvedJitsiFallback = jFallbackCheck.value || '';

  const cleanTitle = sanitizeText(tutorialVideoTitle || '').slice(0, 120);
  assertCleanText(`${footerDevelopedBy || ''} ${footerPoweredBy || ''} ${footerDirectedBy || ''}`);
  const cleanDevelopedBy = sanitizeText(footerDevelopedBy || '').slice(0, 120);
  const cleanPoweredBy = sanitizeText(footerPoweredBy || '').slice(0, 120);
  const cleanDirectedBy = sanitizeText(footerDirectedBy || '').slice(0, 120);
  const cleanPlacements = normalizeCreditsPlacements(creditsPlacements);

  await updateDoc(doc(db, 'system_settings', 'global'), {
    dailyAiLimitPerUser: aiCap,
    dailyWriteLimitPerUser: writeCap,
    aiEnabled: Boolean(aiEnabled),
    zeroCostLockActive: Boolean(zeroCostLockActive),
    pomodoroFocusMinutes: focusMin,
    pomodoroBreakMinutes: breakMin,
    showAttendanceInProgress: showAttendanceInProgress !== false,
    progressAttendanceWeight: attWeight,
    jitsiDomain: resolvedJitsiPrimary,
    jitsiFallbackDomain: resolvedJitsiFallback ? resolvedJitsiFallback : deleteField(),
    tutorialVideoUrl: tutUrlCheck.value ? tutUrlCheck.value : deleteField(),
    tutorialVideoTitle: cleanTitle ? cleanTitle : deleteField(),
    scheduleImportUrl: schedUrlCheck.value ? schedUrlCheck.value : deleteField(),
    footerDevelopedBy: cleanDevelopedBy ? cleanDevelopedBy : deleteField(),
    footerPoweredBy: cleanPoweredBy ? cleanPoweredBy : deleteField(),
    footerDirectedBy: cleanDirectedBy ? cleanDirectedBy : deleteField(),
    creditsTypewriterEnabled: Boolean(creditsTypewriterEnabled),
    creditsPlacements: cleanPlacements,
    updatedBy: uid,
    updatedAt: serverTimestamp()
  });

  const updatedMerged = {
    dailyAiLimitPerUser: aiCap,
    dailyWriteLimitPerUser: writeCap,
    aiEnabled: Boolean(aiEnabled),
    zeroCostLockActive: Boolean(zeroCostLockActive),
    pomodoroFocusMinutes: focusMin,
    pomodoroBreakMinutes: breakMin,
    scheduleImportUrl: schedUrlCheck.value || '',
    showAttendanceInProgress: showAttendanceInProgress !== false,
    progressAttendanceWeight: attWeight,
    jitsiDomain: resolvedJitsiPrimary,
    jitsiFallbackDomain: resolvedJitsiFallback,
    footerDevelopedBy: cleanDevelopedBy,
    footerPoweredBy: cleanPoweredBy || 'Powered by UniCore',
    footerDirectedBy: cleanDirectedBy,
    creditsTypewriterEnabled: Boolean(creditsTypewriterEnabled),
    creditsPlacements: cleanPlacements
  };
  cachePublicSystemSettings(updatedMerged);
  emitRefCacheUpdated('system_settings', { ...DEFAULT_SYSTEM_SETTINGS, ...updatedMerged });

  await logAuditEvent(
    db,
    auth,
    'SETTINGS_CHANGED',
    'HIGH',
    'system_settings/global',
    `Super Admin updated settings: aiLimit=${aiCap}, pomodoro=${focusMin}/${breakMin}m, attWeight=${attWeight}%, jitsi=${resolvedJitsiPrimary}`
  );
}

// --- Academic Placement + Student Roster Verification ---

export async function fetchStudentRosterPreview(db, rawStudentCode) {
  const code = normalizeStudentCode(rawStudentCode);
  if (code.length < 2) return null;
  const ref = doc(db, 'student_roster', code);
  try {
    const snap = await getDocFromServer(ref);
    return snap.exists() ? { id: snap.id, ...snap.data() } : null;
  } catch {
    const snap = await getDoc(ref);
    return snap.exists() ? { id: snap.id, ...snap.data() } : null;
  }
}

export async function saveUserAcademicPlacement(
  db,
  auth,
  { studentCode, enteredFullName = '', departmentId, departmentName, academicYear, sectionName }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const cleanCode = normalizeStudentCode(studentCode);
  if (cleanCode.length < 2 || cleanCode.length > 40) {
    throw new UserValidationError('أدخل كود الطالب الجامعي الصحيح (رقمان على الأقل).');
  }
  assertCleanText(`${enteredFullName || ''} ${departmentName || ''} ${academicYear || ''} ${sectionName || ''}`);
  const yRes = validateBoundedText(academicYear, 'Academic Year', 1, 40);
  if (!yRes.valid) throw new UserValidationError(yRes.reason);
  const sRes = validateBoundedText(sectionName, 'Section', 1, 40);
  if (!sRes.valid) throw new UserValidationError(sRes.reason);
  const cleanDeptName = sanitizeText(departmentName || 'General').slice(0, 80) || 'General';
  const rawName = (enteredFullName || auth.currentUser?.displayName || '').trim();
  const normEnteredName = normalizeArabicName(rawName);
  if (normEnteredName.length < 2) {
    throw new UserValidationError('يرجى إدخال الاسم الكامل المطابق لكشف الكلية.');
  }
  const cleanDisplayName = sanitizeText(rawName).slice(0, 60) || 'Student';

  const cleanDeptId = departmentId && isValidId(departmentId) ? departmentId : '';
  const today = currentUtcDayKey();
  const rosterRef = doc(db, 'student_roster', cleanCode);
  const userRef = doc(db, 'users', uid);
  const nowMs = Date.now();

  const savedPatch = await runTransaction(db, async (tx) => {
    const rosterSnap = await tx.get(rosterRef);
    const userSnap = await tx.get(userRef);

    if (!rosterSnap.exists()) {
      throw new UserValidationError(`كود الطالب (${cleanCode}) غير مسجل في كشف الكلية. تواصل مع السوبر أدمن.`);
    }
    const rData = rosterSnap.data() || {};
    const rosterNorm = normalizeArabicName(rData.normalizedName || rData.studentName || '');
    if (!rosterNorm || rosterNorm !== normEnteredName) {
      throw new UserValidationError('الاسم المدخل لا يطابق الاسم المسجل لهذا الكود في كشف الكلية.');
    }
    const claimed = String(rData.claimedByUid || '').trim();
    if (claimed && claimed !== uid) {
      throw new UserValidationError('هذا الكود الجامعي مستخدم ومرتبط بالفعل بحساب طالب آخر.');
    }

    tx.update(rosterRef, {
      claimedByUid: uid,
      claimedAtMillis: nowMs,
      updatedAt: serverTimestamp()
    });

    const normalizedSecKey = normalizeSectionKey(sRes.value);
    if (!userSnap.exists()) {
      tx.set(userRef, {
        userId: uid,
        displayName: cleanDisplayName,
        role: 'STUDENT',
        aiCallsToday: 0,
        writesToday: 0,
        quotaDayKey: today,
        studentCode: cleanCode,
        departmentId: cleanDeptId,
        departmentName: cleanDeptName,
        academicYear: yRes.value,
        sectionName: sRes.value,
        sectionKey: normalizedSecKey,
        placementCompleted: true,
        lastActiveAtMillis: nowMs,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    } else {
      const existingData = userSnap.data() || {};
      const userUpdates = {
        studentCode: cleanCode,
        displayName: cleanDisplayName,
        departmentId: cleanDeptId,
        departmentName: cleanDeptName,
        academicYear: yRes.value,
        sectionName: sRes.value,
        sectionKey: normalizedSecKey,
        placementCompleted: true,
        lastActiveAtMillis: nowMs,
        updatedAt: serverTimestamp()
      };
      if (typeof existingData.userId !== 'string') userUpdates.userId = uid;
      if (typeof existingData.role !== 'string') userUpdates.role = 'STUDENT';
      if (typeof existingData.aiCallsToday !== 'number') userUpdates.aiCallsToday = 0;
      if (typeof existingData.writesToday !== 'number') userUpdates.writesToday = 0;
      if (typeof existingData.quotaDayKey !== 'string') userUpdates.quotaDayKey = today;
      if (!existingData.createdAt) userUpdates.createdAt = serverTimestamp();
      tx.update(userRef, userUpdates);
    }

    return {
      userId: uid,
      studentCode: cleanCode,
      displayName: cleanDisplayName,
      departmentId: cleanDeptId,
      departmentName: cleanDeptName,
      academicYear: yRes.value,
      sectionName: sRes.value,
      sectionKey: normalizedSecKey,
      placementCompleted: true,
      lastActiveAtMillis: nowMs
    };
  });

  await logAuditEvent(
    db,
    auth,
    'USER_SECTION_UPDATED',
    'INFO',
    `users/${uid}`,
    `Verified code ${cleanCode} & saved placement: ${cleanDeptName} / ${yRes.value} / ${sRes.value}`
  ).catch(() => {});

  return savedPatch;
}

export function subscribeStudentRoster(db, onData, onError) {
  return trackedSnapshot(
    'student_roster',
    query(collection(db, 'student_roster'), limit(150)),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => String(a.studentCode || '').localeCompare(String(b.studentCode || '')));
      onData(list);
    },
    onError
  );
}

export async function upsertRosterEntry(
  db,
  auth,
  { studentCode, studentName, departmentId = null, departmentName = null, academicYear = null, sectionName = null }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const code = normalizeStudentCode(studentCode);
  if (code.length < 2 || code.length > 40) {
    throw new UserValidationError('كود الطالب غير صالح.');
  }
  const nRes = validateBoundedText(studentName, 'Student Name', 2, 80);
  if (!nRes.valid) throw new UserValidationError(nRes.reason);
  const normName = normalizeArabicName(nRes.value).slice(0, 100);
  if (normName.length < 2) throw new UserValidationError('أدخل اسم الطالب بشكل صحيح.');

  const ref = doc(db, 'student_roster', code);
  const existing = await getDoc(ref).catch(() => null);
  const payload = {
    studentName: nRes.value,
    normalizedName: normName,
    departmentId: departmentId && isValidId(departmentId) ? departmentId : deleteField(),
    departmentName: departmentName ? sanitizeText(departmentName).slice(0, 80) : deleteField(),
    academicYear: academicYear ? sanitizeText(academicYear).slice(0, 40) : deleteField(),
    sectionName: sectionName ? sanitizeText(sectionName).slice(0, 40) : deleteField(),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  };

  if (existing && existing.exists()) {
    await updateDoc(ref, payload);
  } else {
    const createDoc = {
      studentCode: code,
      studentName: nRes.value,
      normalizedName: normName,
      updatedBy: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (departmentId && isValidId(departmentId)) createDoc.departmentId = departmentId;
    if (departmentName) createDoc.departmentName = sanitizeText(departmentName).slice(0, 80);
    if (academicYear) createDoc.academicYear = sanitizeText(academicYear).slice(0, 40);
    if (sectionName) createDoc.sectionName = sanitizeText(sectionName).slice(0, 40);
    await setDoc(ref, createDoc);
  }
}

export async function bulkImportRoster(db, auth, rows, departments = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!Array.isArray(rows) || rows.length === 0) {
    throw new UserValidationError('الملف فارغ أو لا يحتوي على أعمدة (كود الطالب، اسم الطالب).');
  }

  let count = 0;
  for (let i = 0; i < rows.length; i += 350) {
    const slice = rows.slice(i, i + 350);
    const batch = writeBatch(db);
    for (const row of slice) {
      const ref = doc(db, 'student_roster', row.studentCode);
      const snap = await getDoc(ref).catch(() => null);
      const matchedDept = row.departmentName
        ? departments.find((d) => normalizeArabicName(d.name) === normalizeArabicName(row.departmentName))
        : null;
      if (snap && snap.exists()) {
        const up = {
          studentName: row.studentName.slice(0, 80),
          normalizedName: row.normalizedName.slice(0, 100),
          updatedBy: uid,
          updatedAt: serverTimestamp()
        };
        if (matchedDept) up.departmentId = matchedDept.id;
        if (row.departmentName) up.departmentName = row.departmentName.slice(0, 80);
        if (row.academicYear) up.academicYear = row.academicYear.slice(0, 40);
        if (row.sectionName) up.sectionName = row.sectionName.slice(0, 40);
        batch.update(ref, up);
      } else {
        const data = {
          studentCode: row.studentCode,
          studentName: row.studentName.slice(0, 80),
          normalizedName: row.normalizedName.slice(0, 100),
          updatedBy: uid,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        };
        if (matchedDept) data.departmentId = matchedDept.id;
        if (row.departmentName) data.departmentName = row.departmentName.slice(0, 80);
        if (row.academicYear) data.academicYear = row.academicYear.slice(0, 40);
        if (row.sectionName) data.sectionName = row.sectionName.slice(0, 40);
        batch.set(ref, data);
      }
      count += 1;
    }
    await batch.commit();
  }

  await logAuditEvent(db, auth, 'ROSTER_IMPORTED', 'INFO', 'student_roster', `Imported/updated ${count} roster entries.`);
  return count;
}

export async function unlinkRosterClaim(db, auth, studentCode) {
  const uid = auth.currentUser?.uid;
  const code = normalizeStudentCode(studentCode);
  await updateDoc(doc(db, 'student_roster', code), {
    claimedByUid: deleteField(),
    claimedAtMillis: deleteField(),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  });
}

export async function deleteRosterEntry(db, studentCode) {
  const code = normalizeStudentCode(studentCode);
  await deleteDoc(doc(db, 'student_roster', code));
}

export async function updateStudentPlacementAsSuperAdmin(
  db,
  auth,
  targetUser,
  { departmentId, departmentName, academicYear, sectionName, studentCode }
) {
  const cleanUid = targetUser?.userId || targetUser?.id;
  if (!isValidId(cleanUid)) throw new UserValidationError('Invalid user ID.');
  const dRes = validateBoundedText(departmentName, 'Department', 2, 80);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);
  const yRes = validateBoundedText(academicYear, 'Academic Year', 1, 40);
  if (!yRes.valid) throw new UserValidationError(yRes.reason);
  const sRes = validateBoundedText(sectionName, 'Section', 1, 40);
  if (!sRes.valid) throw new UserValidationError(sRes.reason);
  const cleanCode = studentCode && String(studentCode).trim()
    ? normalizeStudentCode(studentCode)
    : '';
  if (cleanCode && (cleanCode.length < 2 || cleanCode.length > 40)) {
    throw new UserValidationError('كود الطالب غير صالح.');
  }

  await updateDoc(doc(db, 'users', cleanUid), {
    departmentId: departmentId && isValidId(departmentId) ? departmentId : '',
    departmentName: dRes.value,
    academicYear: yRes.value,
    sectionName: sRes.value,
    sectionKey: normalizeSectionKey(sRes.value),
    studentCode: cleanCode ? cleanCode : deleteField(),
    placementCompleted: true,
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'USER_PLACEMENT_UPDATED',
    'HIGH',
    `users/${cleanUid}`,
    `Super Admin updated placement for ${targetUser.displayName}: ${dRes.value} / ${yRes.value} / ${sRes.value} (code=${cleanCode || '-'}).`
  );
  await sendNotification(db, auth, {
    title: 'تحديث البيانات الأكاديمية',
    body: `تم تحديث بياناتك الدراسية: ${dRes.value} — ${yRes.value} — ${sRes.value}`,
    category: 'ROLE',
    targetUid: cleanUid
  });
}

export async function toggleFavoriteCourse(db, auth, courseId, currentFavoriteIds = []) {
  const uid = auth.currentUser?.uid;
  if (!uid || !courseId) return;
  const set = new Set(Array.isArray(currentFavoriteIds) ? currentFavoriteIds : []);
  if (set.has(courseId)) set.delete(courseId);
  else set.add(courseId);
  const next = Array.from(set).filter((id) => isValidId(id)).slice(0, 100);
  await updateDoc(doc(db, 'users', uid), {
    favoriteCourseIds: next,
    updatedAt: serverTimestamp()
  });
}

export async function toggleAssignmentCompleted(db, auth, assignmentId, currentCompletedIds = []) {
  const uid = auth.currentUser?.uid;
  if (!uid || !assignmentId) return;
  const set = new Set(Array.isArray(currentCompletedIds) ? currentCompletedIds : []);
  if (set.has(assignmentId)) set.delete(assignmentId);
  else set.add(assignmentId);
  const next = Array.from(set).filter((id) => isValidId(id)).slice(0, 200);
  await updateDoc(doc(db, 'users', uid), {
    completedAssignmentIds: next,
    lastActiveAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  });
}

export async function toggleWatchedLecture(db, auth, courseId, currentWatchedIds = []) {
  const uid = auth.currentUser?.uid;
  if (!uid || !courseId) return;
  const set = new Set(Array.isArray(currentWatchedIds) ? currentWatchedIds : []);
  if (set.has(courseId)) set.delete(courseId);
  else set.add(courseId);
  const next = Array.from(set).filter((id) => isValidId(id)).slice(0, 300);
  await updateDoc(doc(db, 'users', uid), {
    watchedLectureIds: next,
    lastActiveAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  });
}

export async function markLectureWatched(db, auth, courseId, currentWatchedIds = []) {
  const uid = auth.currentUser?.uid;
  if (!uid || !courseId) return;
  const current = Array.isArray(currentWatchedIds) ? currentWatchedIds : [];
  if (current.includes(courseId)) return;
  const next = Array.from(new Set([...current, courseId])).filter((id) => isValidId(id)).slice(0, 300);
  await updateDoc(doc(db, 'users', uid), {
    watchedLectureIds: next,
    lastActiveAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  }).catch(() => {});
}

// --- Built-in UniCore Assignments & Submissions ("اللي عليا") ---

export function subscribeAssignments(db, uid, isAdmin, studentYear, onData, onError) {
  if (isAdmin) {
    return trackedSnapshot(
      'assignments',
      query(collection(db, 'assignments'), limit(120)),
      (snap) => {
        const list = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => (Number(a.dueAtMillis) || 0) - (Number(b.dueAtMillis) || 0));
        onData(list);
      },
      onError
    );
  }

  let personalList = [];
  let sharedList = [];
  const emitMerged = () => {
    const map = new Map();
    [...personalList, ...sharedList].forEach((a) => map.set(a.id, a));
    const merged = Array.from(map.values()).sort(
      (a, b) => (Number(a.dueAtMillis) || 0) - (Number(b.dueAtMillis) || 0)
    );
    onData(merged);
  };

  const u1 = trackedSnapshot(
    'assignments',
    query(collection(db, 'assignments'), where('ownerUid', '==', uid), limit(40)),
    (snap) => {
      personalList = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      emitMerged();
    },
    onError
  );
  const u2 = trackedSnapshot(
    'assignments',
    query(
      collection(db, 'assignments'),
      where('ownerUid', '==', 'ALL'),
      where('published', '==', true),
      where('academicYear', 'in', allowedStudentYears(studentYear)),
      limit(80)
    ),
    (snap) => {
      sharedList = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      emitMerged();
    },
    onError
  );

  return () => {
    u1();
    u2();
  };
}

export async function createAssignment(
  db,
  auth,
  {
    title,
    description,
    courseId = '',
    courseTitle = '',
    departmentId = null,
    departmentName = null,
    academicYear = null,
    sectionName = null,
    dueAtMillis,
    maxPoints = 100,
    attachmentFile = null,
    videoUrl = '',
    ownerUid = 'ALL'
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${title} ${description} ${courseTitle}`);
  const tRes = validateBoundedText(title, 'Assignment title', 2, 120);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const dRes = validateBoundedText(description || title, 'Assignment details', 1, 600);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);
  const vRes = validateOptionalHttpsUrl(videoUrl);
  if (!vRes.valid) throw new UserValidationError(vRes.reason);

  let filePayload = null;
  if (attachmentFile) {
    filePayload = await readFileAsBoundedBase64Attachment(attachmentFile, 500 * 1024);
  }

  const dueMs = Number(dueAtMillis) || Date.now() + 2 * 24 * 60 * 60 * 1000;
  const pointsCap = Math.max(1, Math.min(1000, Math.trunc(Number(maxPoints) || 100)));
  let senderName = sanitizeText(auth.currentUser?.displayName || 'UniCore User').slice(0, 60);
  if (senderName.length < 2) senderName = 'User';

  const docRef = doc(collection(db, 'assignments'));
  const cleanYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  const payload = {
    title: tRes.value,
    description: dRes.value,
    academicYear: cleanYear,
    dueAtMillis: dueMs,
    maxPoints: pointsCap,
    sourceType: 'APP',
    ownerUid: ownerUid === 'ALL' ? 'ALL' : uid,
    published: true,
    createdBy: uid,
    createdByName: senderName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  if (courseId && isValidId(courseId)) payload.courseId = courseId;
  if (courseTitle && sanitizeText(courseTitle)) payload.courseTitle = sanitizeText(courseTitle).slice(0, 100);
  if (vRes.value) payload.videoUrl = vRes.value;
  if (filePayload) {
    payload.attachmentBase64 = filePayload.base64;
    payload.attachmentMimeType = filePayload.mimeType;
    payload.attachmentName = filePayload.fileName;
  }
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 1) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }
  if (sectionName && sanitizeText(sectionName)) {
    payload.sectionName = sanitizeText(sectionName).slice(0, 40);
  }

  await setDoc(docRef, payload);

  if (payload.ownerUid === 'ALL') {
    await sendNotification(db, auth, {
      title: `أسينمنت جديد: ${tRes.value}`,
      body: `${courseTitle ? `${courseTitle} • ` : ''}الموعد: ${new Date(dueMs).toLocaleString()}`,
      category: 'ASSIGNMENT',
      targetUid: 'ALL',
      targetDepartmentId: payload.departmentId || null,
      targetDepartmentName: payload.departmentName || null,
      targetYear: payload.academicYear,
      targetSection: payload.sectionName || null,
      targetRoute: 'DUE',
      targetEntityId: docRef.id
    });
  }
  return docRef.id;
}

export async function deleteAssignment(db, assignmentId) {
  if (!isValidId(assignmentId)) throw new UserValidationError('Invalid assignment ID.');
  await deleteDoc(doc(db, 'assignments', assignmentId));
}

export function subscribeAssignmentSubmissions(db, uid, isStaff, onData, onError) {
  const cacheKey = `submissions_${uid}_${isStaff}`;
  const q = isStaff
    ? query(collection(db, 'assignment_submissions'), limit(120))
    : query(collection(db, 'assignment_submissions'), where('userId', '==', uid), limit(120));
  return trackedSnapshot(
    'assignment_submissions',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.updatedAt) - timestampSec(a.updatedAt));
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadAssignmentSubmissionsTtl(db, uid, isStaff, force = false) {
  const cacheKey = `submissions_${uid}_${isStaff}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isStaff
    ? query(collection(db, 'assignment_submissions'), limit(120))
    : query(collection(db, 'assignment_submissions'), where('userId', '==', uid), limit(120));
  const snap = await getDocs(q);
  recordRead('assignment_submissions', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => timestampSec(b.updatedAt) - timestampSec(a.updatedAt));
  writeMemoryTtl(cacheKey, list);
  return list;
}

export async function submitAssignmentWork(db, auth, { assignment, answerText, attachmentFile = null }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!isValidId(assignment?.id)) throw new UserValidationError('Invalid assignment.');
  assertCleanText(answerText || '');
  const cleanAnswer = sanitizeText(answerText || '').slice(0, 4000);

  let filePayload = null;
  if (attachmentFile) {
    filePayload = await readFileAsBoundedBase64Attachment(attachmentFile, 500 * 1024);
  }

  if (!cleanAnswer && !filePayload) {
    throw new UserValidationError('Write an answer or attach a PDF/image file before submitting.');
  }

  let studentName = sanitizeText(auth.currentUser?.displayName || 'Student').slice(0, 60);
  if (studentName.length < 2) studentName = 'Student';

  const subId = `${uid}_${assignment.id}`;
  const existing = await getDoc(doc(db, 'assignment_submissions', subId)).catch(() => null);
  const payload = {
    assignmentId: assignment.id,
    assignmentTitle: sanitizeText(assignment.title || 'Assignment').slice(0, 120) || 'Assignment',
    userId: uid,
    studentName,
    answerText: cleanAnswer,
    status: 'SUBMITTED',
    maxPoints: Math.max(1, Math.min(1000, Math.trunc(Number(assignment.maxPoints) || 100))),
    updatedAt: serverTimestamp()
  };

  if (assignment.courseId && isValidId(assignment.courseId)) payload.courseId = assignment.courseId;
  if (assignment.courseTitle) payload.courseTitle = sanitizeText(assignment.courseTitle).slice(0, 100);
  if (assignment.departmentId && isValidId(assignment.departmentId)) payload.departmentId = assignment.departmentId;
  if (assignment.academicYear) payload.academicYear = sanitizeText(assignment.academicYear).slice(0, 40);
  if (filePayload) {
    payload.attachmentBase64 = filePayload.base64;
    payload.attachmentMimeType = filePayload.mimeType;
    payload.attachmentName = filePayload.fileName;
  }

  if (existing && existing.exists()) {
    const updatePayload = {
      studentName,
      answerText: cleanAnswer,
      updatedAt: serverTimestamp()
    };
    if (filePayload) {
      updatePayload.attachmentBase64 = filePayload.base64;
      updatePayload.attachmentMimeType = filePayload.mimeType;
      updatePayload.attachmentName = filePayload.fileName;
    }
    await updateDoc(doc(db, 'assignment_submissions', subId), updatePayload);
  } else {
    payload.createdAt = serverTimestamp();
    await setDoc(doc(db, 'assignment_submissions', subId), payload);
  }

  await updateDoc(doc(db, 'users', uid), {
    lastActiveAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  }).catch(() => {});
}

export async function gradeAssignmentSubmission(
  db,
  auth,
  { submission, score, maxPoints = 100, feedback = '' }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!isValidId(submission?.id)) throw new UserValidationError('Invalid submission ID.');
  assertCleanText(feedback || '');
  const cleanMax = Math.max(1, Math.min(1000, Math.trunc(Number(maxPoints) || Number(submission.maxPoints) || 100)));
  const cleanScore = Math.max(0, Math.min(cleanMax, Math.trunc(Number(score) || 0)));
  const cleanFeedback = sanitizeText(feedback || '').slice(0, 800);

  const updates = {
    status: 'GRADED',
    score: cleanScore,
    maxPoints: cleanMax,
    gradedBy: uid,
    updatedAt: serverTimestamp()
  };
  if (cleanFeedback) updates.feedback = cleanFeedback;

  await updateDoc(doc(db, 'assignment_submissions', submission.id), updates);

  await logAuditEvent(
    db,
    auth,
    'GRADE_FINALIZED',
    'INFO',
    `assignment_submissions/${submission.id}`,
    `Graded assignment submission '${submission.assignmentTitle}' (${cleanScore}/${cleanMax}).`
  );

  await sendNotification(db, auth, {
    title: submission.assignmentTitle || 'Assignment Graded',
    body: `تم تصحيح الأسينمنت: ${cleanScore} / ${cleanMax}${cleanFeedback ? ` • ${cleanFeedback}` : ''}`,
    category: 'GRADE',
    targetUid: submission.userId,
    targetRoute: 'DUE',
    targetEntityId: submission.assignmentId
  });
}

// --- Per-Section Weekly Schedule ---

export function subscribeScheduleItems(db, isAdmin, studentYear, onData, onError) {
  const cacheKey = `schedule_${isAdmin}_${String(studentYear || '').trim()}`;
  const q = isAdmin
    ? query(collection(db, 'schedule_items'), limit(150))
    : query(
        collection(db, 'schedule_items'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(150)
      );
  const dayNum = (v) => {
    const n = Number(v);
    return Number.isFinite(n) ? n : 0;
  };
  return trackedSnapshot(
    'schedule_items',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort(
          (a, b) =>
            dayNum(a.dayOfWeek) - dayNum(b.dayOfWeek) ||
            String(a.startTimeText || '').localeCompare(String(b.startTimeText || ''))
        );
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadScheduleItemsTtl(db, isAdmin, studentYear, force = false) {
  const cacheKey = `schedule_${isAdmin}_${String(studentYear || '').trim()}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isAdmin
    ? query(collection(db, 'schedule_items'), limit(150))
    : query(
        collection(db, 'schedule_items'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(150)
      );
  const dayNum = (v) => {
    const n = Number(v);
    return Number.isFinite(n) ? n : 0;
  };
  const snap = await getDocs(q);
  recordRead('schedule_items', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort(
      (a, b) =>
        dayNum(a.dayOfWeek) - dayNum(b.dayOfWeek) ||
        String(a.startTimeText || '').localeCompare(String(b.startTimeText || ''))
    );
  writeMemoryTtl(cacheKey, list);
  return list;
}

export async function createScheduleItem(
  db,
  auth,
  {
    title,
    itemType = 'LECTURE',
    dayOfWeek = 0,
    startTimeText,
    endTimeText = '',
    locationOrMode,
    instructorName = '',
    departmentId = null,
    departmentName = null,
    academicYear = null,
    sectionName = null,
    videoUrl = ''
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${title} ${locationOrMode} ${instructorName}`);
  const tRes = validateBoundedText(title, 'Title', 2, 120);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const sRes = validateBoundedText(startTimeText, 'Start time', 1, 20);
  if (!sRes.valid) throw new UserValidationError(sRes.reason);
  const eRes = validateBoundedText(sanitizeText(endTimeText) ? endTimeText : sRes.value, 'End time', 1, 20);
  if (!eRes.valid) throw new UserValidationError(eRes.reason);
  const locRes = validateBoundedText(locationOrMode, 'Location / Hall', 1, 100);
  if (!locRes.valid) throw new UserValidationError(locRes.reason);
  const vRes = validateOptionalHttpsUrl(videoUrl);
  if (!vRes.valid) throw new UserValidationError(vRes.reason);

  const parsedDay = Number(dayOfWeek);
  const normalizedDay = Number.isFinite(parsedDay) ? Math.max(0, Math.min(6, Math.trunc(parsedDay))) : 0;

  const payload = {
    title: tRes.value,
    itemType: ['LECTURE', 'SECTION', 'ASSIGNMENT', 'EXAM'].includes(itemType) ? itemType : 'LECTURE',
    dayOfWeek: normalizedDay,
    startTimeText: sRes.value,
    endTimeText: eRes.value,
    locationOrMode: locRes.value,
    academicYear: sanitizeText(academicYear || '').slice(0, 40) || 'ALL',
    published: true,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (instructorName && sanitizeText(instructorName)) {
    payload.instructorName = sanitizeText(instructorName).slice(0, 60);
  }
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 1) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }
  if (sectionName && sanitizeText(sectionName)) {
    const cleanSec = sanitizeText(sectionName).slice(0, 40);
    payload.sectionName = cleanSec;
    payload.sectionKey = normalizeSectionKey(cleanSec);
  }
  if (vRes.value) payload.videoUrl = vRes.value;

  const docRef = doc(collection(db, 'schedule_items'));
  await setDoc(docRef, payload);
}

export async function bulkImportScheduleItems(db, auth, rows, departments = [], courses = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!Array.isArray(rows) || rows.length === 0) {
    throw new UserValidationError('لم يتم العثور على صفوف صالحة في ملف أو رابط الجدول.');
  }
  let count = 0;
  for (let i = 0; i < rows.length; i += 350) {
    const slice = rows.slice(i, i + 350);
    const batch = writeBatch(db);
    for (const row of slice) {
      const matchedDept = row.departmentName
        ? departments.find((d) => normalizeArabicName(d.name) === normalizeArabicName(row.departmentName))
        : null;
      const matchedCourse = courses.find((c) => normalizeArabicName(c.title) === normalizeArabicName(row.title));
      const payload = {
        title: row.title.slice(0, 120),
        itemType: ['LECTURE', 'SECTION', 'ASSIGNMENT', 'EXAM'].includes(row.itemType) ? row.itemType : 'LECTURE',
        dayOfWeek: Math.max(0, Math.min(6, Number(row.dayOfWeek) || 0)),
        startTimeText: sanitizeText(row.startTimeText || '09:00').slice(0, 20),
        endTimeText: sanitizeText(row.endTimeText || '11:00').slice(0, 20),
        locationOrMode: sanitizeText(row.locationOrMode || 'Hall').slice(0, 100),
        academicYear: sanitizeText(row.academicYear || 'ALL').slice(0, 40) || 'ALL',
        published: true,
        createdBy: uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (row.instructorName) payload.instructorName = sanitizeText(row.instructorName).slice(0, 60);
      if (matchedCourse?.id) payload.courseId = matchedCourse.id;
      if (matchedDept?.id) payload.departmentId = matchedDept.id;
      if (row.departmentName) payload.departmentName = sanitizeText(row.departmentName).slice(0, 80);
      if (row.sectionName) {
        const cleanSec = sanitizeText(row.sectionName).slice(0, 40);
        payload.sectionName = cleanSec;
        payload.sectionKey = normalizeSectionKey(cleanSec);
      }
      if (row.videoUrl) payload.videoUrl = row.videoUrl;
      batch.set(doc(collection(db, 'schedule_items')), payload);
      count += 1;
    }
    await batch.commit();
  }
  await incrementDailyCounter(db, uid, false);
  await logAuditEvent(db, auth, 'SCHEDULE_IMPORTED', 'INFO', 'schedule_items', `Imported ${count} schedule slots.`);
  return count;
}

export async function deleteScheduleItem(db, id) {
  if (!isValidId(id)) throw new UserValidationError('Invalid schedule item ID.');
  await deleteDoc(doc(db, 'schedule_items', id));
}

// --- Consolidated Cohort Weekly Timetable (1 Read/Cohort + 60m Persistent Cache) ---

function matchesStudentTimetableScope(userProfile, timetable) {
  if (!userProfile || !userProfile.placementCompleted) return true;
  const studentDeptId = String(userProfile.departmentId || '').trim();
  const studentDeptName = String(userProfile.departmentName || '').trim();
  const studentYear = String(userProfile.academicYear || '').trim();
  const itemDeptId = String(timetable.departmentId || '').trim();
  const itemDeptName = String(timetable.departmentName || '').trim();
  const itemYear = String(timetable.academicYear || '').trim();

  const deptMatches =
    (!itemDeptId && !itemDeptName) ||
    itemDeptId.toUpperCase() === 'ALL' ||
    itemDeptName.toUpperCase() === 'ALL' ||
    (!studentDeptId && !studentDeptName) ||
    (studentDeptId && studentDeptId === itemDeptId) ||
    (studentDeptName && departmentsMatch(studentDeptName, itemDeptName));

  const yearMatches =
    !itemYear ||
    itemYear.toUpperCase() === 'ALL' ||
    !studentYear ||
    yearsMatch(studentYear, itemYear);

  return Boolean(deptMatches && yearMatches);
}

export async function fetchScheduleTimetables(
  db,
  { isStaff = false, userProfile = null, forceServer = false } = {}
) {
  const cleanYear = String(userProfile?.academicYear || '').trim();
  const cleanSectionKey = String(userProfile?.sectionKey || '').trim();
  const cleanSectionName = String(userProfile?.sectionName || '').trim();
  const cleanDeptName = String(userProfile?.departmentName || '').trim();

  const cacheScopeKey = isStaff
    ? 'staff'
    : `${cleanYear || 'ALL'}_${cleanDeptName || 'ALL'}_${cleanSectionKey || normalizeSectionKey(cleanSectionName)}`;

  if (!forceServer) {
    const cached = readTimetableCache(cacheScopeKey);
    if (cached) {
      return {
        bundles: cached.bundles,
        isFromCache: true,
        isBundledFallback: cached.bundles.some((b) => b.isBundledFallback),
        cachedAtMillis: cached.cachedAtMillis
      };
    }
  }

  let bundles = [];
  if (isStaff) {
    const snap = await getDocs(query(collection(db, 'schedule_timetables'), limit(20)));
    recordRead('schedule_timetables', snap.size, Boolean(snap.metadata?.fromCache));
    bundles = snap.docs.map((d) => ({ id: d.id, ...d.data(), isBundledFallback: false }));
  } else if (cleanYear) {
    const scopeToken = cleanSectionKey ? `${cleanYear}__${cleanSectionKey}` : `${cleanYear}__ALL`;
    const snap = await getDocs(
      query(
        collection(db, 'schedule_timetables'),
        where('allowedScopeKeys', 'array-contains', scopeToken),
        limit(10)
      )
    );
    recordRead('schedule_timetables', snap.size, Boolean(snap.metadata?.fromCache));
    bundles = snap.docs
      .map((d) => ({ id: d.id, ...d.data(), isBundledFallback: false }))
      .filter((tt) => tt.published === true && matchesStudentTimetableScope(userProfile, tt));
  }

  const nowMs = Date.now();
  if (bundles.length > 0) {
    writeTimetableCache(cacheScopeKey, bundles);
    return {
      bundles,
      isFromCache: false,
      isBundledFallback: false,
      cachedAtMillis: nowMs
    };
  }

  const eligibleForOfficialFallback =
    isStaff ||
    !userProfile?.placementCompleted ||
    (yearsMatch(cleanYear || OFFICIAL_RENEWABLE_YEAR, OFFICIAL_RENEWABLE_YEAR) &&
      (!cleanDeptName || departmentsMatch(cleanDeptName, OFFICIAL_RENEWABLE_DEPT)) &&
      (!cleanSectionName || sectionsMatch(cleanSectionName, OFFICIAL_RENEWABLE_SECTION_SCOPE)));

  const fallbackBundles = eligibleForOfficialFallback ? [buildOfficialRenewable2026Timetable()] : [];
  if (fallbackBundles.length > 0) {
    writeTimetableCache(cacheScopeKey, fallbackBundles);
  }
  return {
    bundles: fallbackBundles,
    isFromCache: false,
    isBundledFallback: fallbackBundles.length > 0,
    cachedAtMillis: nowMs
  };
}

export async function publishScheduleTimetableAsSuperAdmin(
  db,
  auth,
  {
    timetableId = OFFICIAL_RENEWABLE_TIMETABLE_ID,
    title,
    universitySubtitle = '',
    departmentId = null,
    departmentName,
    academicYear,
    academicSeason = '2026–2027',
    sectionScope = 'ALL',
    entries = [],
    updatedByName = 'Super Admin',
    published = true
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const safeId =
    String(timetableId || OFFICIAL_RENEWABLE_TIMETABLE_ID)
      .trim()
      .replace(/[^a-zA-Z0-9_-]/g, '_')
      .slice(0, 64) || OFFICIAL_RENEWABLE_TIMETABLE_ID;

  const tRes = validateBoundedText(title, 'Timetable title', 2, 160);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const dRes = validateBoundedText(departmentName, 'Department', 2, 80);
  if (!dRes.valid) throw new UserValidationError(dRes.reason);
  const yRes = validateBoundedText(academicYear, 'Academic year', 1, 40);
  if (!yRes.valid) throw new UserValidationError(yRes.reason);
  if (!Array.isArray(entries) || entries.length === 0) {
    throw new UserValidationError('الجدول لا يحتوي على أي حصص أو محاضرات صالحة.');
  }

  const cleanSeason = sanitizeText(academicSeason).slice(0, 30) || '2026–2027';
  const cleanScope = sanitizeText(sectionScope).slice(0, 60) || 'ALL';
  const cleanSubtitle = sanitizeText(universitySubtitle).slice(0, 180);
  const cleanUpdater = sanitizeText(updatedByName).slice(0, 80) || 'Super Admin';
  const sectionKey = normalizeSectionKey(cleanScope);

  const boundedSlots = entries.slice(0, 120).map((slot, idx) => {
    const scopeText = sanitizeText(slot.sectionScope || 'ALL').slice(0, 60) || 'ALL';
    return {
      academicYear: sanitizeText(slot.academicYear || yRes.value).slice(0, 40) || yRes.value,
      departmentName: sanitizeText(slot.departmentName || dRes.value).slice(0, 80) || dRes.value,
      sectionScope: scopeText,
      sectionKey: normalizeSectionKey(scopeText),
      dayOfWeek: Math.max(0, Math.min(6, Number(slot.dayOfWeek) || 0)),
      dayName: String(slot.dayName || 'Saturday').slice(0, 20),
      slotType: ['LECTURE', 'SECTION', 'ASSIGNMENT', 'EXAM'].includes(slot.slotType) ? slot.slotType : 'LECTURE',
      subject: sanitizeText(slot.subject || '').slice(0, 120) || 'Course',
      instructorName: sanitizeText(slot.instructorName || '-').slice(0, 100) || '-',
      roomOrLab: sanitizeText(slot.roomOrLab || '-').slice(0, 100) || '-',
      startTimeText: sanitizeText(slot.startTimeText || '').slice(0, 30),
      endTimeText: sanitizeText(slot.endTimeText || '').slice(0, 30),
      orderIndex: idx
    };
  });

  const scopeSet = new Set();
  if (published) {
    expandSectionScopeKeys(yRes.value, cleanScope).forEach((k) => {
      if (scopeSet.size < 30) scopeSet.add(k);
    });
    boundedSlots.forEach((slot) => {
      if (scopeSet.size < 30) {
        expandSectionScopeKeys(yRes.value, slot.sectionScope).forEach((k) => {
          if (scopeSet.size < 30) scopeSet.add(k);
        });
      }
    });
  }
  const allowedScopeKeys = Array.from(scopeSet);

  const docRef = doc(db, 'schedule_timetables', safeId);
  const existingSnap = await getDoc(docRef);
  recordRead('schedule_timetables', existingSnap.exists() ? 1 : 0, Boolean(existingSnap.metadata?.fromCache));
  const nextVersion = existingSnap.exists() ? (Number(existingSnap.data()?.version) || 1) + 1 : 1;

  if (existingSnap.exists()) {
    const updatePayload = {
      title: tRes.value,
      universitySubtitle: cleanSubtitle,
      departmentName: dRes.value,
      academicYear: yRes.value,
      academicSeason: cleanSeason,
      sectionScope: cleanScope,
      sectionKey,
      allowedScopeKeys,
      entries: boundedSlots,
      totalPeriods: boundedSlots.length,
      version: nextVersion,
      published: Boolean(published),
      updatedBy: uid,
      updatedByName: cleanUpdater,
      updatedAt: serverTimestamp()
    };
    if (departmentId && isValidId(departmentId)) updatePayload.departmentId = departmentId;
    await updateDoc(docRef, updatePayload);
  } else {
    const createPayload = {
      title: tRes.value,
      universitySubtitle: cleanSubtitle,
      departmentName: dRes.value,
      academicYear: yRes.value,
      academicSeason: cleanSeason,
      sectionScope: cleanScope,
      sectionKey,
      allowedScopeKeys,
      entries: boundedSlots,
      totalPeriods: boundedSlots.length,
      version: nextVersion,
      published: Boolean(published),
      createdBy: uid,
      updatedBy: uid,
      updatedByName: cleanUpdater,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (departmentId && isValidId(departmentId)) createPayload.departmentId = departmentId;
    await setDoc(docRef, createPayload);
  }
  recordWrite(1);
  invalidateTimetableCaches();
  await incrementDailyCounter(db, uid, false);
  await logAuditEvent(
    db,
    auth,
    'TIMETABLE_UPDATED',
    'INFO',
    `schedule_timetables/${safeId}`,
    `Published cohort timetable '${yRes.value} / ${dRes.value}' (${boundedSlots.length} periods, v${nextVersion}).`
  );

  return {
    id: safeId,
    title: tRes.value,
    universitySubtitle: cleanSubtitle,
    departmentId: departmentId || null,
    departmentName: dRes.value,
    academicYear: yRes.value,
    academicSeason: cleanSeason,
    sectionScope: cleanScope,
    sectionKey,
    allowedScopeKeys,
    entries: boundedSlots,
    totalPeriods: boundedSlots.length,
    version: nextVersion,
    published: Boolean(published),
    createdBy: existingSnap.exists() ? existingSnap.data()?.createdBy || uid : uid,
    updatedBy: uid,
    updatedByName: cleanUpdater,
    isBundledFallback: false
  };
}

export async function deleteScheduleTimetableAsSuperAdmin(db, auth, timetableId) {
  if (!isValidId(timetableId)) throw new UserValidationError('Invalid timetable ID.');
  await deleteDoc(doc(db, 'schedule_timetables', timetableId));
  recordWrite(1);
  invalidateTimetableCaches();
  await logAuditEvent(
    db,
    auth,
    'TIMETABLE_DELETED',
    'WARN',
    `schedule_timetables/${timetableId}`,
    `Deleted cohort timetable '${timetableId}'.`
  );
}

// --- Smart Dynamic 20s QR Attendance (30s token TTL + 8s grace) ---

export function subscribeAttendanceSessions(db, isStaff, studentYear, onData, onError) {
  const cacheKey = `att_sessions_${isStaff}_${String(studentYear || '').trim()}`;
  const q = isStaff
    ? query(collection(db, 'attendance_sessions'), limit(100))
    : query(
        collection(db, 'attendance_sessions'),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(100)
      );
  return trackedSnapshot(
    'attendance_sessions',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (Number(b.startedAtMillis) || 0) - (Number(a.startedAtMillis) || 0));
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadAttendanceSessionsTtl(db, isStaff, studentYear, force = false) {
  const cacheKey = `att_sessions_${isStaff}_${String(studentYear || '').trim()}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isStaff
    ? query(collection(db, 'attendance_sessions'), limit(100))
    : query(
        collection(db, 'attendance_sessions'),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(100)
      );
  const snap = await getDocs(q);
  recordRead('attendance_sessions', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => (Number(b.startedAtMillis) || 0) - (Number(a.startedAtMillis) || 0));
  writeMemoryTtl(cacheKey, list);
  return list;
}

export function subscribeSessionAttendanceRecords(db, sessionId, onData, onError) {
  if (!sessionId) {
    onData([]);
    return () => {};
  }
  return trackedSnapshot(
    'attendance_records',
    query(collection(db, 'attendance_sessions', sessionId, 'records'), limit(150)),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (Number(a.checkInMillis) || 0) - (Number(b.checkInMillis) || 0));
      onData(list);
    },
    onError
  );
}

export function subscribeAllAttendanceRecords(db, uid, isStaff, onData, onError) {
  const cacheKey = `att_records_${uid}_${isStaff}`;
  const q = isStaff
    ? query(collectionGroup(db, 'records'), limit(100))
    : query(collectionGroup(db, 'records'), where('userId', '==', uid), limit(100));
  return trackedSnapshot(
    'attendance_records',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (Number(b.checkInMillis) || 0) - (Number(a.checkInMillis) || 0));
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadAllAttendanceRecordsTtl(db, uid, isStaff, force = false) {
  const cacheKey = `att_records_${uid}_${isStaff}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isStaff
    ? query(collectionGroup(db, 'records'), limit(100))
    : query(collectionGroup(db, 'records'), where('userId', '==', uid), limit(100));
  const snap = await getDocs(q);
  recordRead('attendance_records', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => (Number(b.checkInMillis) || 0) - (Number(a.checkInMillis) || 0));
  writeMemoryTtl(cacheKey, list);
  return list;
}

export async function fetchUserEmailForReport(db, uid) {
  if (!uid) return '';
  try {
    const snap = await getDoc(doc(db, 'users', uid, 'private', 'pii'));
    const email = snap.data()?.email || '';
    return email.includes('@') && !email.endsWith('@unicore.edu') ? email : '';
  } catch {
    return '';
  }
}

function makeQrToken() {
  const rand = crypto.randomUUID
    ? crypto.randomUUID().replace(/-/g, '')
    : `${Date.now().toString(36)}${Math.random().toString(36).slice(2)}`;
  return `uc_${rand.slice(0, 16)}`;
}

export async function startAttendanceSession(
  db,
  auth,
  {
    courseId = 'general_course',
    courseName,
    departmentId = null,
    departmentName = null,
    academicYear = 'ALL',
    sectionName = 'ALL',
    lectureId = null,
    scheduleItemId = null
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const cRes = validateBoundedText(courseName, 'Course name', 1, 120);
  if (!cRes.valid) throw new UserValidationError(cRes.reason);
  const safeCourseId = courseId && isValidId(courseId) ? courseId : 'general_course';
  let hostName = sanitizeText(auth.currentUser?.displayName || 'Lecturer').slice(0, 60);
  if (hostName.length < 2) hostName = 'Lecturer';
  const hostEmail = await fetchUserEmailForReport(db, uid);
  const nowMs = estimatedServerNowMillis();
  const dateKey = new Date(nowMs).toISOString().slice(0, 10);
  const activeToken = makeQrToken();
  const tokenExpiresAtMillis = nowMs + 30_000;
  const safeYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  const safeSection = sanitizeText(sectionName || '').slice(0, 40) || 'ALL';
  const safeSectionKey = normalizeSectionKey(safeSection);

  const docRef = doc(collection(db, 'attendance_sessions'));
  const payload = {
    courseId: safeCourseId,
    courseName: cRes.value,
    hostUid: uid,
    hostName,
    academicYear: safeYear,
    sectionName: safeSection,
    sectionKey: safeSectionKey,
    sessionDateKey: dateKey,
    startedAtMillis: nowMs,
    status: 'active',
    activeToken,
    tokenSeq: 1,
    tokenExpiresAtMillis,
    attendanceCount: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (hostEmail) payload.hostEmail = hostEmail;
  if (lectureId && isValidId(lectureId)) payload.lectureId = lectureId;
  if (scheduleItemId && isValidId(scheduleItemId)) payload.scheduleItemId = scheduleItemId;
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName) payload.departmentName = sanitizeText(departmentName).slice(0, 80);

  await setDoc(docRef, payload);
  recordWrite(1);
  await incrementDailyCounter(db, uid, false);
  await logAuditEvent(
    db,
    auth,
    'ATTENDANCE_SESSION_STARTED',
    'INFO',
    `attendance_sessions/${docRef.id}`,
    `Started QR attendance session for ${cRes.value}.`
  );
  return { id: docRef.id, ...payload };
}

export async function rotateAttendanceToken(db, session) {
  if (!session?.id) return null;
  const nowMs = estimatedServerNowMillis();
  const newToken = makeQrToken();
  const newSeq = (Number(session.tokenSeq) || 1) + 1;
  const newExpires = nowMs + 30_000;
  await updateDoc(doc(db, 'attendance_sessions', session.id), {
    previousToken: session.activeToken || '',
    activeToken: newToken,
    tokenSeq: newSeq,
    tokenExpiresAtMillis: newExpires,
    updatedAt: serverTimestamp()
  });
  recordWrite(1);
  return {
    ...session,
    previousToken: session.activeToken,
    activeToken: newToken,
    tokenSeq: newSeq,
    tokenExpiresAtMillis: newExpires
  };
}

export async function endAttendanceSession(db, auth, session, attendanceCount, archiveReportName) {
  if (!session?.id) return;
  await updateDoc(doc(db, 'attendance_sessions', session.id), {
    status: 'ended',
    endedAtMillis: Date.now(),
    attendanceCount: Math.max(0, Number(attendanceCount) || 0),
    archiveReportName: sanitizeText(archiveReportName || '').slice(0, 140),
    updatedAt: serverTimestamp()
  });
  await logAuditEvent(
    db,
    auth,
    'ATTENDANCE_SESSION_ENDED',
    'INFO',
    `attendance_sessions/${session.id}`,
    `Ended QR session (${attendanceCount} attendees).`
  );
}

async function getOrCreateWebDeviceId() {
  try {
    let baseId = localStorage.getItem('unicore_web_device_id_v1');
    if (!baseId) {
      baseId = crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}_${Math.random().toString(36).slice(2)}`;
      localStorage.setItem('unicore_web_device_id_v1', baseId);
    }
    const tz = (() => {
      try {
        return Intl.DateTimeFormat().resolvedOptions().timeZone || '';
      } catch {
        return '';
      }
    })();
    const hwSignals = [
      baseId,
      typeof navigator !== 'undefined' ? navigator.userAgent || '' : '',
      typeof navigator !== 'undefined' ? navigator.platform || '' : '',
      typeof screen !== 'undefined' ? `${screen.width}x${screen.height}` : '',
      tz,
      typeof navigator !== 'undefined' ? String(navigator.hardwareConcurrency || '') : ''
    ].join('|');
    return await sha256HexString(hwSignals);
  } catch {
    return 'web_device_fallback';
  }
}

export async function submitQrAttendanceCheckIn(db, auth, rawQrPayload, studentProfile) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  const parsed = parseQrAttendancePayload(rawQrPayload);
  if (!parsed) throw new UserValidationError('رمز QR غير صالح أو لا يخص نظام حضور UniCore.');
  const studentCode = String(studentProfile?.studentCode || '').trim();
  if (studentCode.length < 2) {
    throw new UserValidationError('يجب توثيق كود الطالب الجامعي أولاً من شاشة البيانات الدراسية.');
  }

  const sessionRef = doc(db, 'attendance_sessions', parsed.sessionId);
  const sessionSnap = await getDocFromServer(sessionRef);
  recordRead('attendance_sessions', sessionSnap.exists() ? 1 : 0, Boolean(sessionSnap.metadata?.fromCache));
  if (!sessionSnap.exists()) {
    throw new UserValidationError('جلسة الحضور غير موجودة أو تم حذفها.');
  }
  const session = { id: sessionSnap.id, ...sessionSnap.data() };
  if (session.status !== 'active') {
    throw new UserValidationError('تم إغلاق جلسة الحضور من قِبل المحاضر.');
  }
  const studentSec = studentProfile?.sectionKey || studentProfile?.sectionName || '';
  const sessionSec = session.sectionKey || session.sectionName || '';
  if (!sectionsMatch(studentSec, sessionSec)) {
    throw new UserValidationError('غير مسموح: جلسة الحضور هذه مخصصة لسكشن آخر غير سكشنك المعتمد.');
  }
  const nowMs = estimatedServerNowMillis();
  const tokenMatched =
    parsed.token === session.activeToken ||
    (session.previousToken && parsed.token === session.previousToken);
  if (!tokenMatched || nowMs > Number(session.tokenExpiresAtMillis || 0) + 8000) {
    throw new UserValidationError('انتهت صلاحية رمز QR المتجدد. امسح الرمز الحالي المعروض.');
  }

  const recordRef = doc(db, 'attendance_sessions', session.id, 'records', uid);
  const existingRecord = await getDocFromServer(recordRef).catch(() => getDoc(recordRef).catch(() => null));
  if (existingRecord) {
    recordRead('attendance_records', existingRecord.exists() ? 1 : 0, Boolean(existingRecord.metadata?.fromCache));
  }
  if (existingRecord && existingRecord.exists()) {
    throw new UserValidationError('تم تسجيل حضورك بالفعل في هذه الجلسة.');
  }

  const deviceIdRaw = await getOrCreateWebDeviceId();
  const deviceHash = (await sha256HexString(`${deviceIdRaw}|${session.id}`)).slice(0, 64);
  const deviceRef = doc(db, 'attendance_sessions', session.id, 'devices', deviceHash);

  const cleanName = sanitizeText(studentProfile?.displayName || 'Student').slice(0, 80) || 'Student';
  const cleanYear = sanitizeText(studentProfile?.academicYear || session.academicYear || 'ALL').slice(0, 40) || 'ALL';
  const cleanSection = sanitizeText(studentProfile?.sectionName || session.sectionName || 'ALL').slice(0, 40) || 'ALL';
  const cleanSectionKey = normalizeSectionKey(cleanSection);

  const batch = writeBatch(db);
  batch.set(deviceRef, {
    userId: uid,
    createdAt: serverTimestamp()
  });
  const recordPayload = {
    sessionId: session.id,
    courseId: session.courseId || 'general_course',
    courseName: session.courseName || 'Course',
    userId: uid,
    studentCode,
    studentName: cleanName,
    academicYear: cleanYear,
    sectionName: cleanSection,
    sectionKey: cleanSectionKey,
    checkInMillis: nowMs,
    status: 'PRESENT',
    scannedToken: parsed.token,
    deviceId: deviceHash,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (studentProfile?.departmentName) {
    recordPayload.departmentName = sanitizeText(studentProfile.departmentName).slice(0, 80);
  }
  batch.set(recordRef, recordPayload);
  await batch.commit();
  recordWrite(2);
  return recordPayload;
}

export async function deleteAttendanceSessionAsSuperAdmin(db, auth, session) {
  const sessionId = session?.id;
  if (!isValidId(sessionId)) throw new UserValidationError('Invalid attendance session ID.');

  const [recordsSnap, devicesSnap] = await Promise.all([
    getDocs(collection(db, 'attendance_sessions', sessionId, 'records')),
    getDocs(collection(db, 'attendance_sessions', sessionId, 'devices'))
  ]);

  const docsToDelete = [...recordsSnap.docs, ...devicesSnap.docs];
  for (let i = 0; i < docsToDelete.length; i += 350) {
    const slice = docsToDelete.slice(i, i + 350);
    const batch = writeBatch(db);
    slice.forEach((d) => batch.delete(d.ref));
    await batch.commit();
  }

  await deleteDoc(doc(db, 'attendance_sessions', sessionId));
  await logAuditEvent(
    db,
    auth,
    'ATTENDANCE_SESSION_DELETED',
    'HIGH',
    `attendance_sessions/${sessionId}`,
    `Super Admin deleted QR attendance session '${session.courseName || sessionId}' and ${recordsSnap.docs.length} records.`
  );
}

export async function upsertManualAttendanceRecord(
  db,
  auth,
  { session, targetStudent = null, rawStudentCode = '', rawStudentName = '', status = 'PRESENT' }
) {
  const actorUid = auth.currentUser?.uid;
  if (!actorUid) throw new UserValidationError('Not authenticated.');
  const code = normalizeStudentCode(targetStudent?.studentCode || rawStudentCode);
  if (code.length < 2) throw new UserValidationError('أدخل كود الطالب الصحيح.');
  const cleanName = sanitizeText(targetStudent?.displayName || rawStudentName).slice(0, 80);
  if (cleanName.length < 2) throw new UserValidationError('أدخل اسم الطالب.');
  const safeStatus = ['PRESENT', 'LATE', 'EXCUSED'].includes(status) ? status : 'PRESENT';
  const targetDocId = targetStudent?.userId || `manual_${code}`;
  const cleanSection = targetStudent?.sectionName || session.sectionName || 'ALL';
  const payload = {
    sessionId: session.id,
    courseId: session.courseId || 'general_course',
    courseName: session.courseName || 'Course',
    userId: targetDocId,
    studentCode: code,
    studentName: cleanName,
    academicYear: targetStudent?.academicYear || session.academicYear || 'ALL',
    sectionName: cleanSection,
    sectionKey: normalizeSectionKey(cleanSection),
    checkInMillis: Date.now(),
    status: safeStatus,
    recordedByUid: actorUid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  const dept = targetStudent?.departmentName || session.departmentName;
  if (dept) payload.departmentName = sanitizeText(dept).slice(0, 80);
  await setDoc(doc(db, 'attendance_sessions', session.id, 'records', targetDocId), payload);
}

// --- Embedded Live Lectures (Jitsi Meet) & Attendance ---

export function subscribeLectures(db, isStaff, studentYear, onData, onError) {
  const q = isStaff
    ? query(collection(db, 'lectures'), limit(100))
    : query(
        collection(db, 'lectures'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(100)
      );
  return trackedSnapshot(
    'lectures',
    q,
    (snap) => {
      const rank = { live: 0, scheduled: 1, ended: 2 };
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort(
          (a, b) =>
            (rank[a.status] ?? 1) - (rank[b.status] ?? 1) ||
            (Number(a.scheduledAt) || 0) - (Number(b.scheduledAt) || 0)
        );
      onData(list);
    },
    onError
  );
}

export async function createLecture(
  db,
  auth,
  {
    title,
    courseName,
    courseId = '',
    scheduledAt = Date.now(),
    durationMinutes = 60,
    startLiveImmediately = false,
    departmentId = null,
    departmentName = null,
    academicYear = null,
    sectionName = null
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${title} ${courseName}`);
  const tRes = validateBoundedText(title, 'Lecture title', 2, 120);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const cRes = validateBoundedText(courseName, 'Course name', 2, 100);
  if (!cRes.valid) throw new UserValidationError(cRes.reason);

  const whenMs = Number(scheduledAt) || Date.now();
  const dur = Math.max(10, Math.min(360, Math.trunc(Number(durationMinutes) || 60)));
  let doctorName = sanitizeText(auth.currentUser?.displayName || 'Instructor').slice(0, 60);
  if (doctorName.length < 2) doctorName = 'Instructor';

  const cleanYear = sanitizeText(academicYear || '').slice(0, 40) || 'ALL';
  const cleanSection = sanitizeText(sectionName || '').slice(0, 40) || 'ALL';
  const cleanSectionKey = normalizeSectionKey(cleanSection);
  const status = startLiveImmediately ? 'live' : 'scheduled';
  const roomName = generateSafeJitsiRoomName(cRes.value);

  const docRef = doc(collection(db, 'lectures'));
  const payload = {
    title: tRes.value,
    courseName: cRes.value,
    doctorId: uid,
    doctorName,
    year: cleanYear,
    academicYear: cleanYear,
    section: cleanSection,
    sectionName: cleanSection,
    sectionKey: cleanSectionKey,
    scheduledAt: whenMs,
    durationMinutes: dur,
    status,
    roomName,
    published: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  if (courseId && isValidId(courseId)) payload.courseId = courseId;
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 1) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }

  await setDoc(docRef, payload);

  await logAuditEvent(
    db,
    auth,
    'LECTURE_CREATED',
    'INFO',
    `lectures/${docRef.id}`,
    `Created live lecture '${tRes.value}' (${status}) in room ${roomName}.`
  );

  await sendNotification(db, auth, {
    title: status === 'live' ? `🔴 بث مباشر الآن: ${tRes.value}` : `محاضرة جديدة: ${tRes.value}`,
    body: `${cRes.value} • ${doctorName}`,
    category: 'LECTURE',
    targetUid: 'ALL',
    targetDepartmentId: payload.departmentId || null,
    targetDepartmentName: payload.departmentName || null,
    targetYear: cleanYear,
    targetSection: cleanSection,
    targetRoute: 'CAMPUS',
    targetEntityId: docRef.id
  });

  return docRef.id;
}

export async function updateLectureStatus(db, auth, lecture, nextStatus) {
  if (!isValidId(lecture?.id)) throw new UserValidationError('Invalid lecture ID.');
  if (!['scheduled', 'live', 'ended'].includes(nextStatus)) {
    throw new UserValidationError('Invalid lecture status.');
  }
  const updates = {
    status: nextStatus,
    updatedAt: serverTimestamp()
  };
  if (
    nextStatus === 'live' &&
    (!isValidJitsiRoomName(lecture.roomName) || lecture.status === 'ended')
  ) {
    updates.roomName = generateSafeJitsiRoomName(lecture.courseName || lecture.title);
  }

  await updateDoc(doc(db, 'lectures', lecture.id), updates);

  await logAuditEvent(
    db,
    auth,
    'LECTURE_STATUS_CHANGED',
    'INFO',
    `lectures/${lecture.id}`,
    `Lecture '${lecture.title}' status changed to '${nextStatus}'.`
  );

  if (nextStatus === 'live') {
    await sendNotification(db, auth, {
      title: `🔴 المحاضرة بدأت الآن: ${lecture.title}`,
      body: `${lecture.courseName} • اضغط للانضمام للغرفة المباشرة`,
      category: 'LECTURE',
      targetUid: 'ALL',
      targetDepartmentId: lecture.departmentId || null,
      targetDepartmentName: lecture.departmentName || null,
      targetYear: lecture.academicYear || lecture.year || 'ALL',
      targetSection: lecture.sectionName || lecture.section || null,
      targetRoute: 'CAMPUS',
      targetEntityId: lecture.id
    });
  }
}

export async function regenerateLectureRoom(db, auth, lecture) {
  if (!isValidId(lecture?.id)) throw new UserValidationError('Invalid lecture ID.');
  const newRoom = generateSafeJitsiRoomName(lecture.courseName || lecture.title);
  await updateDoc(doc(db, 'lectures', lecture.id), {
    roomName: newRoom,
    status: 'live',
    updatedAt: serverTimestamp()
  });

  await logAuditEvent(
    db,
    auth,
    'LECTURE_ROOM_RESTARTED',
    'INFO',
    `lectures/${lecture.id}`,
    `Regenerated live room for '${lecture.title}' -> ${newRoom}.`
  );

  return newRoom;
}

export async function deleteLecture(db, auth, lectureId) {
  if (!isValidId(lectureId)) throw new UserValidationError('Invalid lecture ID.');
  await deleteDoc(doc(db, 'lectures', lectureId));
  if (auth) {
    await logAuditEvent(
      db,
      auth,
      'LECTURE_DELETED',
      'INFO',
      `lectures/${lectureId}`,
      'Deleted lecture.'
    );
  }
}

export async function recordLectureAttendance(db, auth, lecture) {
  const uid = auth.currentUser?.uid;
  if (!uid || !isValidId(lecture?.id)) return;
  let studentName = sanitizeText(auth.currentUser?.displayName || 'Student').slice(0, 60);
  if (studentName.length < 2) studentName = 'Student';

  const payload = {
    userId: uid,
    lectureId: lecture.id,
    studentName,
    joinedAtMillis: Date.now()
  };
  if (lecture.courseId && isValidId(lecture.courseId)) payload.courseId = lecture.courseId;
  if (lecture.courseName) payload.courseName = sanitizeText(lecture.courseName).slice(0, 100);
  if (lecture.doctorId && isValidId(lecture.doctorId)) payload.doctorId = lecture.doctorId;
  if (lecture.year || lecture.academicYear) {
    payload.year = sanitizeText(lecture.academicYear || lecture.year).slice(0, 40);
  }
  if (lecture.section || lecture.sectionName) {
    payload.section = sanitizeText(lecture.sectionName || lecture.section).slice(0, 40);
  }

  await setDoc(doc(db, 'lectures', lecture.id, 'attendance', uid), payload);
  await updateDoc(doc(db, 'users', uid), {
    lastActiveAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  }).catch(() => {});
}

export function subscribeLectureAttendances(db, uid, isStaff, onData, onError) {
  const cacheKey = `lecture_att_${uid}_${isStaff}`;
  const q = isStaff
    ? query(collectionGroup(db, 'attendance'), limit(100))
    : query(collectionGroup(db, 'attendance'), where('userId', '==', uid), limit(100));
  return trackedSnapshot(
    'lecture_attendance',
    q,
    (snap) => {
      const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      writeMemoryTtl(cacheKey, list);
      onData(list);
    },
    onError
  );
}

export async function loadLectureAttendancesTtl(db, uid, isStaff, force = false) {
  const cacheKey = `lecture_att_${uid}_${isStaff}`;
  if (!force) {
    const cached = readMemoryTtl(cacheKey, HOME_SUMMARY_TTL_MS);
    if (cached) return cached;
  }
  const q = isStaff
    ? query(collectionGroup(db, 'attendance'), limit(100))
    : query(collectionGroup(db, 'attendance'), where('userId', '==', uid), limit(100));
  const snap = await getDocs(q);
  recordRead('lecture_attendance', snap.size, Boolean(snap.metadata?.fromCache));
  const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  writeMemoryTtl(cacheKey, list);
  return list;
}

// --- Instructions for Everyone ("تعليمات للكل") ---

export function subscribeInstructions(db, isAdmin, studentYear, onData, onError) {
  const q = isAdmin
    ? query(collection(db, 'instructions'), limit(80))
    : query(
        collection(db, 'instructions'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(80)
      );
  return trackedSnapshot(
    'instructions',
    q,
    (snap) => {
      const rank = { PINNED: 0, IMPORTANT: 1, NORMAL: 2 };
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort(
          (a, b) =>
            (rank[a.priority] ?? 2) - (rank[b.priority] ?? 2) ||
            timestampSec(b.createdAt) - timestampSec(a.createdAt)
        );
      onData(list);
    },
    onError
  );
}

export async function createInstruction(
  db,
  auth,
  { title, body, priority = 'NORMAL', departmentId = null, departmentName = null, academicYear = null, sectionName = null }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(`${title} ${body}`);
  const tRes = validateBoundedText(title, 'Instruction title', 2, 120);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const bRes = validateBoundedText(body, 'Instruction message', 2, 1000);
  if (!bRes.valid) throw new UserValidationError(bRes.reason);

  let createdByName = sanitizeText(auth.currentUser?.displayName || 'Admin').slice(0, 60);
  if (createdByName.length < 2) createdByName = 'Admin';

  const payload = {
    title: tRes.value,
    body: bRes.value,
    priority: ['NORMAL', 'IMPORTANT', 'PINNED'].includes(priority) ? priority : 'NORMAL',
    academicYear: sanitizeText(academicYear || '').slice(0, 40) || 'ALL',
    published: true,
    createdBy: uid,
    createdByName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (departmentName && sanitizeText(departmentName).length >= 1) {
    payload.departmentName = sanitizeText(departmentName).slice(0, 80);
  }
  if (sectionName && sanitizeText(sectionName)) {
    payload.sectionName = sanitizeText(sectionName).slice(0, 40);
  }

  await setDoc(doc(collection(db, 'instructions')), payload);
  await sendNotification(db, auth, {
    title: tRes.value,
    body: bRes.value.slice(0, 140),
    category: 'ANNOUNCEMENT',
    targetUid: 'ALL',
    targetDepartmentId: payload.departmentId || null,
    targetDepartmentName: payload.departmentName || null,
    targetYear: payload.academicYear,
    targetSection: payload.sectionName || null
  });
}

export async function deleteInstruction(db, id) {
  if (!isValidId(id)) throw new UserValidationError('Invalid instruction ID.');
  await deleteDoc(doc(db, 'instructions', id));
}

// --- Section Messages ("مسدجات السكشن") ---

export function subscribeSectionMessages(db, isAdmin, studentYear, onData, onError) {
  const cleanYear = sanitizeText(studentYear || '').slice(0, 40);
  if (!isAdmin && !cleanYear) {
    onData([]);
    return () => {};
  }
  const q = isAdmin
    ? query(collection(db, 'section_messages'), orderBy('createdAt', 'desc'), limit(120))
    : query(
        collection(db, 'section_messages'),
        where('academicYear', '==', cleanYear),
        limit(100)
      );
  return trackedSnapshot(
    'section_messages',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => {
          const pinDiff = Number(Boolean(b.isPinned)) - Number(Boolean(a.isPinned));
          if (pinDiff !== 0) return pinDiff;
          const ta = a.createdAt?.toMillis?.() ?? Number.MAX_SAFE_INTEGER;
          const tb = b.createdAt?.toMillis?.() ?? Number.MAX_SAFE_INTEGER;
          return tb - ta;
        });
      onData(list);
    },
    onError
  );
}

export async function sendSectionMessage(
  db,
  auth,
  { departmentId = null, departmentName = 'General', academicYear, sectionName, userRole, text, isPinned = false, videoUrl = '' }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  assertCleanText(text);
  const tRes = validateBoundedText(text, 'Section message', 1, 800);
  if (!tRes.valid) throw new UserValidationError(tRes.reason);
  const yRes = validateBoundedText(academicYear, 'Academic Year', 1, 40);
  if (!yRes.valid) throw new UserValidationError(yRes.reason);
  const sRes = validateBoundedText(sectionName, 'Section', 1, 40);
  if (!sRes.valid) throw new UserValidationError(sRes.reason);
  const vRes = validateOptionalHttpsUrl(videoUrl);
  if (!vRes.valid) throw new UserValidationError(vRes.reason);

  let senderName = sanitizeText(auth.currentUser?.displayName || 'UniCore User').slice(0, 60);
  if (senderName.length < 2) senderName = 'User';
  const role = normalizeUserRole(userRole);
  const isStaff = role !== 'STUDENT';

  const payload = {
    departmentName: sanitizeText(departmentName || 'General').slice(0, 80) || 'General',
    academicYear: yRes.value,
    sectionName: sRes.value,
    senderUid: uid,
    senderName,
    senderRole: role,
    messageType: isStaff ? 'NOTICE' : 'MESSAGE',
    isPinned: isStaff ? Boolean(isPinned) : false,
    text: tRes.value,
    createdAt: serverTimestamp()
  };
  if (departmentId && isValidId(departmentId)) payload.departmentId = departmentId;
  if (vRes.value) payload.videoUrl = vRes.value;

  await setDoc(doc(collection(db, 'section_messages')), payload);
}

export async function deleteSectionMessage(db, id, auth = null) {
  if (!isValidId(id)) throw new UserValidationError('Invalid section message ID.');
  await deleteDoc(doc(db, 'section_messages', id));
  if (auth) {
    await logAuditEvent(
      db,
      auth,
      'SECTION_MESSAGE_DELETED',
      'INFO',
      `section_messages/${id}`,
      'Deleted section message.'
    );
  }
}

// --- Curriculum-Linked Challenge Question Bank ---

export function subscribeChallengeQuestions(db, isAdmin, studentYear, onData, onError) {
  const q = isAdmin
    ? query(collection(db, 'challenge_questions'), limit(150))
    : query(
        collection(db, 'challenge_questions'),
        where('published', '==', true),
        where('academicYear', 'in', allowedStudentYears(studentYear)),
        limit(150)
      );
  return trackedSnapshot(
    'challenge_questions',
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => timestampSec(b.createdAt) - timestampSec(a.createdAt));
      onData(list);
    },
    onError
  );
}

function buildValidatedQuestionPayload(uid, createdByName, course, questionText, options, correctIdx, explanation, sourceType) {
  assertCleanText(`${questionText} ${explanation} ${(options || []).join(' ')}`);
  if (!isValidId(course?.id)) throw new UserValidationError('Invalid course selected.');
  const qRes = validateBoundedText(questionText, 'Question', 5, 400);
  if (!qRes.valid) throw new UserValidationError(qRes.reason);
  const expRes = validateBoundedText(explanation, 'Explanation', 2, 400);
  if (!expRes.valid) throw new UserValidationError(expRes.reason);
  const cTitleRes = validateBoundedText(course.title || 'Course', 'Course title', 2, 120);
  if (!cTitleRes.valid) throw new UserValidationError(cTitleRes.reason);

  const cleanOpts = (Array.isArray(options) ? options : [])
    .map((o) => sanitizeText(String(o || '')).slice(0, 180))
    .filter((o) => o.length >= 1)
    .slice(0, 4);
  if (cleanOpts.length < 2) {
    throw new UserValidationError('Provide at least 2 valid options.');
  }
  const safeCorrect = Math.max(0, Math.min(Math.round(Number(correctIdx) || 0), cleanOpts.length - 1));
  const cleanYear = sanitizeText(course.academicYear || 'ALL').slice(0, 40) || 'ALL';
  const cleanSection = sanitizeText(course.sectionName || '').slice(0, 40);

  const payload = {
    courseId: course.id,
    courseTitle: cTitleRes.value,
    academicYear: cleanYear,
    question: qRes.value,
    options: cleanOpts,
    correctIdx: safeCorrect,
    explanation: expRes.value,
    sourceType: sourceType === 'AI_GENERATED' ? 'AI_GENERATED' : 'MANUAL',
    published: true,
    createdBy: uid,
    createdByName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (course.departmentId && isValidId(course.departmentId)) {
    payload.departmentId = course.departmentId;
  }
  if (course.departmentName && sanitizeText(course.departmentName)) {
    payload.departmentName = sanitizeText(course.departmentName).slice(0, 80);
  }
  if (cleanSection) {
    payload.sectionName = cleanSection;
    payload.sectionKey = normalizeSectionKey(cleanSection);
  }
  return payload;
}

export async function createChallengeQuestion(
  db,
  auth,
  { course, question, options, correctIdx, explanation, sourceType = 'MANUAL' }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  let createdByName = sanitizeText(auth.currentUser?.displayName || 'Instructor').slice(0, 60);
  if (createdByName.length < 2) createdByName = 'Instructor';

  const payload = buildValidatedQuestionPayload(
    uid,
    createdByName,
    course,
    question,
    options,
    correctIdx,
    explanation,
    sourceType
  );
  const ref = doc(collection(db, 'challenge_questions'));
  await setDoc(ref, payload);
  await incrementDailyCounter(db, uid, false).catch(() => {});
  await logAuditEvent(
    db,
    auth,
    'CHALLENGE_QUESTION_UPDATED',
    'INFO',
    `challenge_questions/${ref.id}`,
    `Added ${payload.sourceType} challenge question for ${payload.courseTitle}`
  ).catch(() => {});
  return ref.id;
}

export async function bulkCreateChallengeQuestions(db, auth, { course, drafts }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new UserValidationError('Not authenticated.');
  if (!Array.isArray(drafts) || drafts.length === 0) {
    throw new UserValidationError('No generated questions to save.');
  }
  let createdByName = sanitizeText(auth.currentUser?.displayName || 'Instructor').slice(0, 60);
  if (createdByName.length < 2) createdByName = 'Instructor';

  const batch = writeBatch(db);
  let savedCount = 0;
  for (const draft of drafts.slice(0, 10)) {
    const payload = buildValidatedQuestionPayload(
      uid,
      createdByName,
      course,
      draft.question,
      draft.options,
      draft.correctIdx,
      draft.explanation,
      'AI_GENERATED'
    );
    const ref = doc(collection(db, 'challenge_questions'));
    batch.set(ref, payload);
    savedCount += 1;
  }
  await batch.commit();
  await incrementDailyCounter(db, uid, false).catch(() => {});
  await logAuditEvent(
    db,
    auth,
    'CHALLENGE_QUESTION_UPDATED',
    'INFO',
    `challenge_questions/bulk_${course.id}`,
    `Saved ${savedCount} AI-generated challenge questions for ${course.title}`
  ).catch(() => {});
  return savedCount;
}

export async function deleteChallengeQuestion(db, auth, questionId) {
  if (!isValidId(questionId)) throw new UserValidationError('Invalid question ID.');
  await deleteDoc(doc(db, 'challenge_questions', questionId));
  if (auth) {
    await logAuditEvent(
      db,
      auth,
      'CHALLENGE_QUESTION_UPDATED',
      'INFO',
      `challenge_questions/${questionId}`,
      'Deleted challenge question.'
    ).catch(() => {});
  }
}

// --- XP & Streak Public-Safe Leaderboard ---

export function subscribeLeaderboardEntries(db, uid, isStaff, studentYear, onData, onError) {
  const cleanYear = sanitizeText(studentYear || '').slice(0, 40);
  const col = collection(db, 'leaderboard_entries');
  const q = isStaff
    ? query(col, limit(150))
    : cleanYear && cleanYear.toUpperCase() !== 'ALL'
      ? query(col, where('academicYear', '==', cleanYear), limit(100))
      : query(col, where('userId', '==', uid), limit(10));
  return trackedSnapshot(
    'leaderboard_entries',
    q,
    (snap) => {
      const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      onData(list);
    },
    onError
  );
}

export async function syncMyLeaderboardEntry(
  db,
  auth,
  userProfile,
  { totalXp = 0, streakCount = 0, roundsCompleted = 0, lastRoundId = -1 }
) {
  const uid = auth.currentUser?.uid;
  if (!uid || !isValidId(uid)) return;
  const role = normalizeUserRole(userProfile?.role);
  if (role !== 'STUDENT') return;

  let displayName = sanitizeText(userProfile?.displayName || userProfile?.name || auth.currentUser?.displayName || 'Student').slice(0, 60);
  if (displayName.length < 2) displayName = 'Student';

  const docRef = doc(db, 'leaderboard_entries', uid);
  const existingSnap = await getDoc(docRef);
  recordRead('leaderboard_entries', 1, Boolean(existingSnap.metadata?.fromCache));
  const nowMillis = estimatedServerNowMillis();
  const maxRoundBound = Math.floor(nowMillis / 43_200_000) + 1;

  if (!existingSnap.exists()) {
    const reqXp = Math.max(0, Math.round(Number(totalXp) || 0));
    const reqStreak = Math.max(0, Math.round(Number(streakCount) || 0));
    const reqRounds = Math.max(0, Math.round(Number(roundsCompleted) || 0));
    const reqLastRound = Math.min(maxRoundBound, Math.max(-1, Math.round(Number(lastRoundId) ?? -1)));
    const payload = {
      userId: uid,
      displayName,
      role: 'STUDENT',
      totalXp: Math.min(reqXp, 75),
      streakCount: Math.min(reqStreak, 4),
      roundsCompleted: Math.min(reqRounds, 1),
      lastRoundId: reqLastRound,
      updatedAtMillis: nowMillis,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (userProfile?.departmentId && isValidId(userProfile.departmentId)) {
      payload.departmentId = userProfile.departmentId;
    }
    if (userProfile?.departmentName && sanitizeText(userProfile.departmentName)) {
      payload.departmentName = sanitizeText(userProfile.departmentName).slice(0, 80);
    }
    if (userProfile?.academicYear && sanitizeText(userProfile.academicYear)) {
      payload.academicYear = sanitizeText(userProfile.academicYear).slice(0, 40);
    }
    if (userProfile?.sectionName && sanitizeText(userProfile.sectionName)) {
      payload.sectionName = sanitizeText(userProfile.sectionName).slice(0, 40);
    }
    if (userProfile?.sectionKey && sanitizeText(userProfile.sectionKey)) {
      payload.sectionKey = sanitizeText(userProfile.sectionKey).slice(0, 40);
    }
    await setDoc(docRef, payload);
    recordWrite(1);
  } else {
    const ex = existingSnap.data() || {};
    const prevXp = Math.max(0, Number(ex.totalXp) || 0);
    const prevStreak = Math.max(0, Number(ex.streakCount) || 0);
    const prevRounds = Math.max(0, Number(ex.roundsCompleted) || 0);
    const prevLastRound = Number.isFinite(Number(ex.lastRoundId)) ? Number(ex.lastRoundId) : -1;

    const reqXp = Math.max(0, Math.round(Number(totalXp) || 0));
    const reqStreak = Math.max(0, Math.round(Number(streakCount) || 0));
    const reqRounds = Math.max(0, Math.round(Number(roundsCompleted) || 0));
    const reqLastRound = Math.min(maxRoundBound, Math.max(-1, Math.round(Number(lastRoundId) ?? -1)));

    const safeLastRound = Math.min(maxRoundBound, Math.max(prevLastRound, reqLastRound));
    const canAdvanceRound = prevRounds === 0 || safeLastRound > prevLastRound;
    const safeRounds = canAdvanceRound ? Math.max(prevRounds, Math.min(reqRounds, prevRounds + 1)) : prevRounds;
    const maxDelta = safeRounds > prevRounds ? 40 : 15;
    const roundXpCeiling = (safeRounds + 1) * 185;
    const safeXp = Math.max(prevXp, Math.min(reqXp, prevXp + maxDelta, roundXpCeiling));
    const roundStreakCeiling = (safeRounds + 1) * 10;
    const safeStreak = reqStreak === 0 ? 0 : Math.min(reqStreak, prevStreak + 1, roundStreakCeiling);

    const patch = {
      displayName,
      totalXp: safeXp,
      streakCount: safeStreak,
      roundsCompleted: safeRounds,
      lastRoundId: safeLastRound,
      updatedAtMillis: Math.max(nowMillis, Number(ex.updatedAtMillis) || 0),
      updatedAt: serverTimestamp()
    };
    if (userProfile?.departmentId && isValidId(userProfile.departmentId)) {
      patch.departmentId = userProfile.departmentId;
    }
    if (userProfile?.departmentName && sanitizeText(userProfile.departmentName)) {
      patch.departmentName = sanitizeText(userProfile.departmentName).slice(0, 80);
    }
    if (userProfile?.academicYear && sanitizeText(userProfile.academicYear)) {
      patch.academicYear = sanitizeText(userProfile.academicYear).slice(0, 40);
    }
    if (userProfile?.sectionName && sanitizeText(userProfile.sectionName)) {
      patch.sectionName = sanitizeText(userProfile.sectionName).slice(0, 40);
    }
    if (userProfile?.sectionKey && sanitizeText(userProfile.sectionKey)) {
      patch.sectionKey = sanitizeText(userProfile.sectionKey).slice(0, 40);
    }
    await updateDoc(docRef, patch);
    recordWrite(1);
  }
}
