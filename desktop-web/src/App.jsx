import React, { useEffect, useMemo, useRef, useState } from 'react';
import { onAuthStateChanged } from 'firebase/auth';
import {
  Activity,
  Ban,
  Bell,
  CalendarDays,
  ClipboardList,
  Clock,
  Home,
  LogOut,
  Menu,
  MessageSquare,
  RefreshCw,
  School,
  Settings,
  Sparkles,
  Trophy,
  User,
  Users
} from 'lucide-react';
import { getFirebaseClients, signOutUnified } from './firebase/config';
import {
  DEFAULT_SYSTEM_SETTINGS,
  deleteAttendanceSessionAsSuperAdmin,
  deleteScheduleTimetableAsSuperAdmin,
  ensureUserSessionProfile,
  fetchScheduleTimetables,
  forceRefreshServerCache,
  getCachedPublicSystemSettings,
  getCachedUserRole,
  loadAllAttendanceRecordsTtl,
  loadAssignmentSubmissionsTtl,
  loadAttendanceSessionsTtl,
  loadLectureAttendancesTtl,
  loadQuizAttemptsTtl,
  loadQuizzesTtl,
  loadScheduleItemsTtl,
  matchesNotificationScope,
  matchesStudentScope,
  normalizeUserRole,
  probeServerClockOffset,
  publishScheduleTimetableAsSuperAdmin,
  recordLectureAttendance,
  regenerateLectureRoom,
  subscribeAcademicSections,
  subscribeAllAttendanceRecords,
  subscribeAssignments,
  subscribeAssignmentSubmissions,
  subscribeAttendanceSessions,
  subscribeAuditLogs,
  subscribeChallengeQuestions,
  subscribeCourses,
  subscribeDepartments,
  subscribeDriveFolders,
  subscribeInstructions,
  subscribeLeaderboardEntries,
  subscribeLectureAttendances,
  subscribeLectures,
  subscribeNotifications,
  subscribeQuizAttempts,
  subscribeQuizzes,
  subscribeRoleInvites,
  subscribeScheduleItems,
  subscribeSessionAttendanceRecords,
  subscribeStudentRoster,
  subscribeSupportMessages,
  subscribeSystemSettings,
  subscribeUserProfile,
  subscribeUsersDirectory,
  startAttendanceSession,
  rotateAttendanceToken,
  endAttendanceSession,
  submitQrAttendanceCheckIn,
  syncMyLeaderboardEntry,
  updateSystemSettingsAsSuperAdmin,
  upsertManualAttendanceRecord,
  fetchUserEmailForReport
} from './data/firestoreService';
import {
  resetQuotaStats,
  setTestModeEnabled,
  subscribeQuotaStats
} from './data/sessionQuotaTracker';
import {
  DRIVE_INDEX_TTL_MS,
  invalidateTimetableCaches,
  readTtlJson,
  writeTtlJson
} from './data/webCacheService';
import { currentRoundId, loadFunState } from './data/funTrivia';
import { stringsFor } from './i18n/strings';
import { safeUserErrorMessage } from './security/validators';
import { departmentsMatch, sectionsMatch } from './utils/arabicNormalize';
import { playUniCoreChime } from './utils/soundPlayer';
import AuthView from './components/AuthView';
import HomeDashboardView from './components/HomeDashboardView';
import CoursesView from './components/CoursesView';
import AssignmentsView from './components/AssignmentsView';
import CampusHubView from './components/CampusHubView';
import ChallengesView from './components/ChallengesView';
import PlacementModal from './components/PlacementModal';
import LiveLectureModal from './components/LiveLectureModal';
import AiTutorView from './components/AiTutorView';
import AccountConsoleView from './components/AccountConsoleView';
import { HostAttendanceQrModal, StudentQrScannerModal } from './components/AttendanceQrModals';
import ChatView from './components/ChatView';
import NotificationsDrawer from './components/NotificationsDrawer';
import StudentsDirectoryView from './components/StudentsDirectoryView';
import { SuperAdminDiagnosticsPanel, SuperAdminTestModeHud } from './components/SuperAdminDiagnosticsPanel';
import CreditsBanner from './components/CreditsBanner';
import { UniCoreEmblem } from './components/UniCoreLogo';

const PREFS_KEY = 'unicore_prefs_v1';
const POMODORO_KEY = 'unicore_pomodoro_v1';

function loadPomodoroState(defaultFocusSec, defaultBreakSec) {
  try {
    const raw = localStorage.getItem(POMODORO_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      const phase = parsed.phase === 'BREAK' ? 'BREAK' : 'FOCUS';
      const endAtMs = Number(parsed.endAtMs) || 0;
      const running = Boolean(parsed.running);
      if (running && endAtMs > Date.now()) {
        return {
          phase,
          running: true,
          endAtMs,
          remainingSeconds: Math.max(1, Math.ceil((endAtMs - Date.now()) / 1000))
        };
      }
      if (running && endAtMs > 0 && endAtMs <= Date.now()) {
        const nextPhase = phase === 'FOCUS' ? 'BREAK' : 'FOCUS';
        return {
          phase: nextPhase,
          running: false,
          endAtMs: 0,
          remainingSeconds: nextPhase === 'FOCUS' ? defaultFocusSec : defaultBreakSec
        };
      }
      const rem = Number(parsed.remainingSeconds);
      return {
        phase,
        running: false,
        endAtMs: 0,
        remainingSeconds: rem > 0 ? rem : phase === 'FOCUS' ? defaultFocusSec : defaultBreakSec
      };
    }
  } catch {
    // Default below
  }
  return {
    phase: 'FOCUS',
    running: false,
    endAtMs: 0,
    remainingSeconds: defaultFocusSec
  };
}

function loadPrefs() {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      return {
        language: parsed.language === 'ENGLISH' ? 'ENGLISH' : 'ARABIC',
        themeMode: ['SYSTEM', 'DARK', 'LIGHT'].includes(parsed.themeMode) ? parsed.themeMode : 'DARK',
        desktopNotificationsEnabled: parsed.desktopNotificationsEnabled !== false,
        soundEnabled: parsed.soundEnabled !== false,
        readNotificationIds: Array.isArray(parsed.readNotificationIds) ? parsed.readNotificationIds : [],
        reminded24hIds: Array.isArray(parsed.reminded24hIds) ? parsed.reminded24hIds : []
      };
    }
  } catch {
    // Default below
  }
  return {
    language: 'ARABIC',
    themeMode: 'DARK',
    desktopNotificationsEnabled: true,
    soundEnabled: true,
    readNotificationIds: [],
    reminded24hIds: []
  };
}

export default function App() {
  const [clients, setClients] = useState(() => getFirebaseClients());
  const [prefs, setPrefs] = useState(loadPrefs);
  const [authReady, setAuthReady] = useState(false);
  const [currentUser, setCurrentUser] = useState(null);
  const [toast, setToast] = useState('');

  const strings = useMemo(() => stringsFor(prefs.language), [prefs.language]);

  // Persist prefs & apply dir/theme to documentElement
  useEffect(() => {
    try {
      localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
    } catch {
      // Non-fatal
    }
    document.documentElement.lang = prefs.language === 'ENGLISH' ? 'en' : 'ar';
    document.documentElement.dir = prefs.language === 'ENGLISH' ? 'ltr' : 'rtl';
  }, [prefs]);

  useEffect(() => {
    const media = window.matchMedia?.('(prefers-color-scheme: dark)');
    const applyTheme = () => {
      const isDark =
        prefs.themeMode === 'DARK' || (prefs.themeMode === 'SYSTEM' && media?.matches);
      document.documentElement.setAttribute('data-theme', isDark ? 'dark' : 'light');
    };
    applyTheme();
    media?.addEventListener?.('change', applyTheme);
    return () => media?.removeEventListener?.('change', applyTheme);
  }, [prefs.themeMode]);

  useEffect(() => {
    if (!clients?.auth) {
      setAuthReady(true);
      setCurrentUser(null);
      return;
    }
    const unsub = onAuthStateChanged(clients.auth, (user) => {
      setCurrentUser(user);
      setAuthReady(true);
    });
    return unsub;
  }, [clients]);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(''), 4000);
    return () => clearTimeout(t);
  }, [toast]);

  const cycleTheme = () => {
    setPrefs((prev) => ({
      ...prev,
      themeMode:
        prev.themeMode === 'SYSTEM' ? 'DARK' : prev.themeMode === 'DARK' ? 'LIGHT' : 'SYSTEM'
    }));
  };

  if (!authReady) {
    return (
      <div className="auth-page">
        <div className="spinner" style={{ width: '36px', height: '36px', color: 'var(--primary)' }} />
      </div>
    );
  }

  return (
    <>
      {!currentUser || !clients ? (
        <AuthView
          strings={strings}
          language={prefs.language}
          themeMode={prefs.themeMode}
          onToggleLanguage={(language) => setPrefs((p) => ({ ...p, language }))}
          onCycleTheme={cycleTheme}
          clients={clients}
          onClientsUpdated={setClients}
          onShowToast={setToast}
        />
      ) : (
        <AuthenticatedShell
          key={currentUser.uid}
          clients={clients}
          onClientsUpdated={setClients}
          currentUser={currentUser}
          strings={strings}
          prefs={prefs}
          setPrefs={setPrefs}
          onShowToast={setToast}
        />
      )}

      {toast ? (
        <div className="snackbar" role="status">
          <span>{toast}</span>
        </div>
      ) : null}
    </>
  );
}

function AuthenticatedShell({
  clients,
  onClientsUpdated,
  currentUser,
  strings,
  prefs,
  setPrefs,
  onShowToast
}) {
  const { auth, db } = clients;
  const uid = currentUser.uid;
  const [nowMs, setNowMs] = useState(() => Date.now());

  const [tab, setTab] = useState('HOME');
  const [showNotifications, setShowNotifications] = useState(false);
  const [showTopMenu, setShowTopMenu] = useState(false);
  const [isTakingQuiz, setIsTakingQuiz] = useState(false);
  const [showPlacementModal, setShowPlacementModal] = useState(false);

  const [userRole, setUserRole] = useState(() => normalizeUserRole(getCachedUserRole(uid) || 'STUDENT'));
  const [userProfile, setUserProfile] = useState(null);
  const [systemSettings, setSystemSettings] = useState(() => ({
    ...DEFAULT_SYSTEM_SETTINGS,
    ...getCachedPublicSystemSettings()
  }));
  const [courses, setCourses] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [academicSections, setAcademicSections] = useState([]);
  const [assignments, setAssignments] = useState([]);
  const [submissions, setSubmissions] = useState([]);
  const [scheduleItems, setScheduleItems] = useState([]);
  const [timetableState, setTimetableState] = useState({
    bundles: [],
    isLoading: true,
    isRefreshing: false,
    isFromCache: false,
    isBundledFallback: false,
    cachedAtMillis: 0,
    error: null
  });
  const [lectures, setLectures] = useState([]);
  const [lectureAttendances, setLectureAttendances] = useState([]);
  const [activeLecture, setActiveLecture] = useState(null);
  const [instructions, setInstructions] = useState([]);
  const [driveFolders, setDriveFolders] = useState([]);
  const [driveFoldersLoaded, setDriveFoldersLoaded] = useState(false);
  const [driveFiles, setDriveFiles] = useState(() => {
    const fresh = readTtlJson('unicore_drive_index_v1', DRIVE_INDEX_TTL_MS);
    if (Array.isArray(fresh)) return fresh;
    try {
      const raw = localStorage.getItem('unicore_drive_index_v1');
      const parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  });
  const [isDriveRefreshing, setIsDriveRefreshing] = useState(false);
  const [isForceRefreshing, setIsForceRefreshing] = useState(false);
  const [downloadedDriveIds, setDownloadedDriveIds] = useState(() => new Set());
  const [downloadingOfflineIds, setDownloadingOfflineIds] = useState(() => new Set());
  const [isBatchDownloadingOffline, setIsBatchDownloadingOffline] = useState(false);
  const [quizzes, setQuizzes] = useState([]);
  const [attempts, setAttempts] = useState([]);
  const [attendanceSessions, setAttendanceSessions] = useState([]);
  const [attendanceRecords, setAttendanceRecords] = useState([]);
  const [studentRoster, setStudentRoster] = useState([]);
  const [activeHostSessionId, setActiveHostSessionId] = useState(null);
  const [activeSessionRecords, setActiveSessionRecords] = useState([]);
  const [showStudentQrModal, setShowStudentQrModal] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [supportMessages, setSupportMessages] = useState([]);
  const [usersDirectory, setUsersDirectory] = useState([]);
  const [roleInvites, setRoleInvites] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [challengeQuestions, setChallengeQuestions] = useState([]);
  const [leaderboardEntries, setLeaderboardEntries] = useState([]);
  const [showDiagnostics, setShowDiagnostics] = useState(false);
  const [quotaStats, setQuotaStats] = useState({
    sessionReads: 0,
    sessionWrites: 0,
    cacheHits: 0,
    skippedHeartbeatWrites: 0,
    activeListeners: 0,
    testModeEnabled: false
  });

  const [pomodoroState, setPomodoroState] = useState(() => loadPomodoroState(25 * 60, 5 * 60));
  const prevPomodoroBoundsRef = useRef({ focusSec: 25 * 60, breakSec: 5 * 60 });
  const lastRoundRef = useRef(currentRoundId(Date.now()));
  const seenNotifsRef = useRef({ initialized: false, ids: new Set() });
  const lastFoldersSigRef = useRef(null);
  const leaderboardBackfilledUidRef = useRef(null);

  useEffect(() => {
    let active = true;
    window.unicoreDesktop?.getCachedDriveState?.()
      .then((cached) => {
        if (!active || !cached) return;
        if (Array.isArray(cached.files) && cached.files.length > 0) {
          setDriveFiles((prev) => (prev.length > 0 ? prev : cached.files));
        }
        if (Array.isArray(cached.downloadedIds)) {
          setDownloadedDriveIds(new Set(cached.downloadedIds));
        }
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [uid]);

  useEffect(() => {
    let active = true;
    probeServerClockOffset().catch(() => {});
    ensureUserSessionProfile(db, auth)
      .then((role) => {
        if (active) setUserRole(role);
      })
      .catch((err) => onShowToast(safeUserErrorMessage(err, 'Unable to initialize profile.')));
    return () => {
      active = false;
    };
  }, [db, auth, uid]);

  useEffect(() => subscribeQuotaStats(setQuotaStats), []);

  useEffect(() => {
    const unsubProfile = subscribeUserProfile(
      db,
      uid,
      (profile) => {
        setUserProfile(profile);
        if (profile?.role) {
          setUserRole(normalizeUserRole(profile.role));
        }
      },
      (err) => onShowToast(safeUserErrorMessage(err, 'Unable to load profile.'))
    );
    const unsubSettings = subscribeSystemSettings(db, setSystemSettings);
    return () => {
      unsubProfile();
      unsubSettings();
    };
  }, [db, uid]);

  const isDisabledNonSuper = Boolean(userProfile?.accountDisabled) && userRole !== 'SUPER_ADMIN';
  const banUntilMillis = Number(userProfile?.banUntilMillis || 0);
  const isTimedBannedNonSuper = banUntilMillis > nowMs && userRole !== 'SUPER_ADMIN';
  const isBlockedNonSuper = isDisabledNonSuper || isTimedBannedNonSuper;
  const isAdmin = userRole !== 'STUDENT';
  const studentYear = userProfile?.academicYear || '';

  useEffect(() => {
    if (banUntilMillis <= Date.now()) return undefined;
    const id = setInterval(() => setNowMs(Date.now()), 5000);
    return () => clearInterval(id);
  }, [banUntilMillis]);

  const [homeRefreshTick, setHomeRefreshTick] = useState(0);

  const loadTimetableBundles = async (forceServer = false) => {
    setTimetableState((prev) => ({
      ...prev,
      isLoading: prev.bundles.length === 0,
      isRefreshing: forceServer,
      error: null
    }));
    try {
      const res = await fetchScheduleTimetables(db, {
        isStaff: isAdmin,
        userProfile,
        forceServer
      });
      setTimetableState({
        bundles: res.bundles,
        isLoading: false,
        isRefreshing: false,
        isFromCache: res.isFromCache,
        isBundledFallback: res.isBundledFallback,
        cachedAtMillis: res.cachedAtMillis,
        error: null
      });
    } catch (err) {
      setTimetableState((prev) => ({
        ...prev,
        isLoading: false,
        isRefreshing: false,
        error: safeUserErrorMessage(err, 'تعذر تحميل الجدول الدراسي.')
      }));
    }
  };

  useEffect(() => {
    if (isBlockedNonSuper) return;
    if (tab !== 'HOME' && tab !== 'CAMPUS') return;
    loadTimetableBundles(false);
  }, [
    db,
    isAdmin,
    isBlockedNonSuper,
    tab,
    userProfile?.academicYear,
    userProfile?.sectionKey,
    userProfile?.departmentName,
    homeRefreshTick
  ]);

  useEffect(() => {
    if (isBlockedNonSuper) return undefined;
    const unsubs = [
      subscribeCourses(db, isAdmin, studentYear, setCourses, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync courses.'))),
      subscribeDepartments(db, setDepartments, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync departments.'))),
      subscribeAcademicSections(db, setAcademicSections, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync academic sections.'))),
      subscribeAssignments(db, uid, isAdmin, studentYear, setAssignments, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync assignments.'))),
      subscribeLectures(db, isAdmin, studentYear, setLectures, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync live lectures.'))),
      subscribeNotifications(db, uid, isAdmin, studentYear, setNotifications, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync notifications.')))
    ];
    return () => unsubs.forEach((u) => u && u());
  }, [db, uid, userRole, isAdmin, isBlockedNonSuper, studentYear]);

  // Tab-gated listeners + 5-min TTL Home Dashboard summary loaders
  useEffect(() => {
    if (isBlockedNonSuper) return undefined;
    let cancelled = false;
    const unsubs = [];

    if (tab === 'DUE' || tab === 'STUDENTS') {
      unsubs.push(
        subscribeAssignmentSubmissions(db, uid, isAdmin, setSubmissions, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync submissions.'))
        )
      );
    } else if (tab === 'HOME') {
      loadAssignmentSubmissionsTtl(db, uid, isAdmin)
        .then((list) => {
          if (!cancelled) setSubmissions(list);
        })
        .catch(() => {});
    }

    if (tab === 'CAMPUS') {
      unsubs.push(
        subscribeScheduleItems(db, isAdmin, studentYear, setScheduleItems, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync schedule.'))
        ),
        subscribeInstructions(db, isAdmin, studentYear, setInstructions, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync instructions.'))
        )
      );
    } else if (tab === 'HOME') {
      loadScheduleItemsTtl(db, isAdmin, studentYear)
        .then((list) => {
          if (!cancelled) setScheduleItems(list);
        })
        .catch(() => {});
    }

    if (tab === 'CAMPUS' || tab === 'STUDENTS') {
      unsubs.push(
        subscribeLectureAttendances(db, uid, isAdmin, setLectureAttendances, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync lecture attendance.'))
        )
      );
    } else if (tab === 'HOME') {
      loadLectureAttendancesTtl(db, uid, isAdmin)
        .then((list) => {
          if (!cancelled) setLectureAttendances(list);
        })
        .catch(() => {});
    }

    if (tab === 'COURSES' || tab === 'AI_TUTOR' || tab === 'CHALLENGES') {
      unsubs.push(
        subscribeDriveFolders(
          db,
          isAdmin,
          studentYear,
          (folders) => {
            setDriveFolders(folders);
            setDriveFoldersLoaded(true);
          },
          (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync study library.'))
        )
      );
    }

    if (tab === 'CHALLENGES' || tab === 'COURSES' || tab === 'STUDENTS') {
      unsubs.push(
        subscribeQuizzes(db, isAdmin, studentYear, setQuizzes, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync quizzes.'))
        ),
        subscribeQuizAttempts(db, uid, isAdmin, setAttempts, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync quiz attempts.'))
        )
      );
    } else if (tab === 'HOME') {
      loadQuizzesTtl(db, isAdmin, studentYear)
        .then((list) => {
          if (!cancelled) setQuizzes(list);
        })
        .catch(() => {});
      loadQuizAttemptsTtl(db, uid, isAdmin)
        .then((list) => {
          if (!cancelled) setAttempts(list);
        })
        .catch(() => {});
    }

    const attLive =
      tab === 'CAMPUS' ||
      tab === 'COURSES' ||
      tab === 'STUDENTS' ||
      showStudentQrModal ||
      Boolean(activeHostSessionId);
    if (attLive) {
      unsubs.push(
        subscribeAttendanceSessions(db, isAdmin, studentYear, setAttendanceSessions, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync QR attendance sessions.'))
        ),
        subscribeAllAttendanceRecords(db, uid, isAdmin, setAttendanceRecords, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync attendance records.'))
        )
      );
    } else if (tab === 'HOME') {
      loadAttendanceSessionsTtl(db, isAdmin, studentYear)
        .then((list) => {
          if (!cancelled) setAttendanceSessions(list);
        })
        .catch(() => {});
      loadAllAttendanceRecordsTtl(db, uid, isAdmin)
        .then((list) => {
          if (!cancelled) setAttendanceRecords(list);
        })
        .catch(() => {});
    }

    return () => {
      cancelled = true;
      unsubs.forEach((u) => u && u());
    };
  }, [
    db,
    uid,
    isAdmin,
    isBlockedNonSuper,
    studentYear,
    tab,
    showStudentQrModal,
    activeHostSessionId,
    homeRefreshTick
  ]);

  // Off-tab gated listeners: Challenges (question bank + leaderboard)
  useEffect(() => {
    if (isBlockedNonSuper || (tab !== 'CHALLENGES' && tab !== 'CAMPUS')) return undefined;
    const u1 = subscribeChallengeQuestions(db, isAdmin, studentYear, setChallengeQuestions, (e) =>
      onShowToast(safeUserErrorMessage(e, 'Unable to sync challenge questions.'))
    );
    const u2 =
      tab === 'CHALLENGES'
        ? subscribeLeaderboardEntries(db, uid, isAdmin, studentYear, setLeaderboardEntries, (e) =>
            onShowToast(safeUserErrorMessage(e, 'Unable to sync leaderboard.'))
          )
        : null;
    return () => {
      u1?.();
      u2?.();
    };
  }, [db, uid, isAdmin, isBlockedNonSuper, studentYear, tab]);

  // Off-tab gated listeners: Account / Admin / Students consoles
  useEffect(() => {
    if (isBlockedNonSuper) return undefined;
    const unsubs = [];
    if (tab === 'ACCOUNT') {
      unsubs.push(
        subscribeSupportMessages(db, uid, userRole, setSupportMessages, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync support messages.'))
        )
      );
      if (isAdmin) {
        unsubs.push(
          subscribeRoleInvites(db, setRoleInvites, (e) =>
            onShowToast(safeUserErrorMessage(e, 'Unable to sync role invites.'))
          )
        );
      } else {
        setRoleInvites([]);
      }
      if (userRole === 'SUPER_ADMIN') {
        unsubs.push(
          subscribeAuditLogs(db, setAuditLogs, (e) =>
            onShowToast(safeUserErrorMessage(e, 'Unable to sync audit logs.'))
          ),
          subscribeStudentRoster(db, setStudentRoster, (e) =>
            onShowToast(safeUserErrorMessage(e, 'Unable to sync student roster.'))
          )
        );
      } else {
        setAuditLogs([]);
        setStudentRoster([]);
      }
    }
    if (isAdmin && (tab === 'ACCOUNT' || tab === 'STUDENTS')) {
      unsubs.push(
        subscribeUsersDirectory(db, setUsersDirectory, (e) =>
          onShowToast(safeUserErrorMessage(e, 'Unable to sync users directory.'))
        )
      );
    } else if (!isAdmin) {
      setUsersDirectory([]);
    }
    return () => unsubs.forEach((u) => u && u());
  }, [db, uid, userRole, isAdmin, isBlockedNonSuper, tab]);

  // One-time student XP backfill to public-safe leaderboard_entries
  useEffect(() => {
    if (userRole !== 'STUDENT' || !userProfile || userProfile.userId !== uid) return;
    if (leaderboardBackfilledUidRef.current === uid) return;
    const localFun = loadFunState();
    leaderboardBackfilledUidRef.current = uid;
    if ((localFun.totalXp || 0) > 0 || (localFun.roundsCompleted || 0) > 0) {
      syncMyLeaderboardEntry(db, auth, userProfile, {
        totalXp: localFun.totalXp,
        streakCount: localFun.streakCount,
        roundsCompleted: localFun.roundsCompleted,
        lastRoundId: localFun.lastCompletedRoundId
      }).catch(() => {});
    }
  }, [db, auth, uid, userRole, userProfile]);

  useEffect(() => {
    if (!activeHostSessionId) {
      setActiveSessionRecords([]);
      return undefined;
    }
    return subscribeSessionAttendanceRecords(db, activeHostSessionId, setActiveSessionRecords, (e) =>
      onShowToast(safeUserErrorMessage(e, 'Unable to sync session attendance.'))
    );
  }, [db, activeHostSessionId]);

  const refreshDriveNow = async (foldersToSync = driveFolders, forceRefresh = false) => {
    if (!window.unicoreDesktop?.syncDriveFolders) return;
    if (!foldersToSync.length) {
      setDriveFiles([]);
      try { localStorage.removeItem('unicore_drive_index_v1'); } catch {}
      return;
    }
    if (!forceRefresh) {
      const fresh = readTtlJson('unicore_drive_index_v1', DRIVE_INDEX_TTL_MS);
      if (Array.isArray(fresh) && fresh.length > 0) {
        setDriveFiles(fresh);
        return;
      }
    }
    setIsDriveRefreshing(true);
    try {
      const res = await window.unicoreDesktop.syncDriveFolders({
        folders: foldersToSync,
        forceRefresh
      });
      if (Array.isArray(res?.downloadedIds)) {
        setDownloadedDriveIds(new Set(res.downloadedIds));
      }
      if (res?.files?.length > 0) {
        setDriveFiles(res.files);
        writeTtlJson('unicore_drive_index_v1', res.files);
      } else if (!res?.error) {
        setDriveFiles([]);
        writeTtlJson('unicore_drive_index_v1', []);
      } else if (driveFiles.length === 0) {
        onShowToast('Unable to refresh study files.');
      }
    } catch (err) {
      if (driveFiles.length === 0) onShowToast(safeUserErrorMessage(err, 'Unable to refresh study files.'));
    } finally {
      setIsDriveRefreshing(false);
    }
  };

  const driveFoldersSignature = useMemo(
    () =>
      driveFolders
        .map((f) => `${f.folderId || f.id}:${f.title || ''}:${f.updatedAt?.seconds || 0}`)
        .sort()
        .join('|'),
    [driveFolders]
  );

  useEffect(() => {
    if (!driveFoldersLoaded) return;
    if (lastFoldersSigRef.current === driveFoldersSignature) return;
    lastFoldersSigRef.current = driveFoldersSignature;
    refreshDriveNow(driveFolders, false);
  }, [driveFoldersSignature, driveFoldersLoaded]);

  const handleForceRefreshCache = async () => {
    if (isForceRefreshing) return;
    setIsForceRefreshing(true);
    try {
      await probeServerClockOffset().catch(() => {});
      const refreshedSettings = await forceRefreshServerCache(db);
      if (refreshedSettings) {
        setSystemSettings(refreshedSettings);
      }
      setHomeRefreshTick((n) => n + 1);
      invalidateTimetableCaches();
      await loadTimetableBundles(true);
      lastFoldersSigRef.current = null;
      await refreshDriveNow(driveFolders, true);
      onShowToast(strings.forceRefreshSuccessToast);
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not refresh cache.'));
    } finally {
      setIsForceRefreshing(false);
    }
  };

  const markDriveDownloaded = (fileId) => {
    if (!fileId) return;
    setDownloadedDriveIds((prev) => {
      if (prev.has(fileId)) return prev;
      const next = new Set(prev);
      next.add(fileId);
      return next;
    });
  };

  const handleSaveDriveOffline = async (item) => {
    if (!window.unicoreDesktop?.downloadAndOpenDriveFile || !item?.fileId) return;
    setDownloadingOfflineIds((prev) => new Set(prev).add(item.fileId));
    try {
      const res = await window.unicoreDesktop.downloadAndOpenDriveFile({
        ...item,
        openExternally: false,
        skipDownloadsCopy: true
      });
      if (res?.localPath || res?.base64 || res?.textContent) {
        markDriveDownloaded(item.fileId);
        onShowToast(`${strings.offlineReadyBadge}: ${res.fileName || item.name}`);
      } else {
        onShowToast(item.name);
      }
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not save offline'));
    } finally {
      setDownloadingOfflineIds((prev) => {
        const next = new Set(prev);
        next.delete(item.fileId);
        return next;
      });
    }
  };

  const handleRemoveDriveOffline = async (item) => {
    if (!window.unicoreDesktop?.deleteOfflineDriveFile || !item?.fileId) return;
    try {
      const res = await window.unicoreDesktop.deleteOfflineDriveFile(item.fileId);
      if (res?.ok) {
        if (Array.isArray(res.downloadedIds)) {
          setDownloadedDriveIds(new Set(res.downloadedIds));
        } else {
          setDownloadedDriveIds((prev) => {
            const next = new Set(prev);
            next.delete(item.fileId);
            return next;
          });
        }
        onShowToast(`${strings.removeOfflineAction}: ${item.name}`);
      } else if (res?.error) {
        onShowToast('Could not remove offline file.');
      }
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not remove offline file'));
    }
  };

  const handleDownloadAllOffline = async (items) => {
    if (!window.unicoreDesktop?.downloadAndOpenDriveFile) return;
    const pending = (items || []).filter((f) => !f.isSubFolder && !downloadedDriveIds.has(f.fileId));
    if (!pending.length) return;
    setIsBatchDownloadingOffline(true);
    let savedCount = 0;
    try {
      const queue = [...pending];
      const workers = Array.from({ length: Math.min(3, queue.length) }, async () => {
        while (queue.length > 0) {
          const item = queue.shift();
          if (!item) break;
          setDownloadingOfflineIds((prev) => new Set(prev).add(item.fileId));
          try {
            const res = await window.unicoreDesktop.downloadAndOpenDriveFile({
              ...item,
              openExternally: false,
              skipDownloadsCopy: true
            });
            if (res?.localPath || res?.base64 || res?.textContent) {
              markDriveDownloaded(item.fileId);
              savedCount += 1;
            }
          } catch {
            // continue remaining files
          } finally {
            setDownloadingOfflineIds((prev) => {
              const next = new Set(prev);
              next.delete(item.fileId);
              return next;
            });
          }
        }
      });
      await Promise.all(workers);
      if (savedCount > 0) {
        onShowToast(`${strings.offlineReadyBadge} (${savedCount})`);
      }
    } finally {
      setIsBatchDownloadingOffline(false);
    }
  };

  const scopedNotifications = useMemo(
    () => notifications.filter((n) => matchesNotificationScope(n, uid, userProfile, userRole)),
    [notifications, uid, userProfile, userRole]
  );

  // Desktop Notification + Custom UniCore Sound on newly arriving notifications
  useEffect(() => {
    if (!scopedNotifications.length) return;
    const state = seenNotifsRef.current;
    if (!state.initialized) {
      scopedNotifications.forEach((n) => state.ids.add(n.id));
      state.initialized = true;
      return;
    }
    const fresh = scopedNotifications.filter((n) => !state.ids.has(n.id));
    fresh.forEach((n) => state.ids.add(n.id));
    const actionable = fresh.filter((n) => !prefs.readNotificationIds.includes(n.id) && n.senderUid !== uid);
    if (actionable.length > 0 && prefs.soundEnabled) {
      playUniCoreChime();
    }
    if (
      prefs.desktopNotificationsEnabled &&
      typeof Notification !== 'undefined' &&
      Notification.permission === 'granted'
    ) {
      actionable.slice(0, 3).forEach((n) => {
        new Notification(n.title, { body: n.body, icon: '/assets/icon.png' });
      });
    }
  }, [scopedNotifications, prefs.desktopNotificationsEnabled, prefs.soundEnabled, prefs.readNotificationIds, uid]);

  // 24h-Before-Deadline Assignment Reminder Scheduler (checks every 60s)
  useEffect(() => {
    if (isBlockedNonSuper || !assignments.length) return undefined;
    const completedIds = Array.isArray(userProfile?.completedAssignmentIds)
      ? userProfile.completedAssignmentIds
      : [];
    const checkDueReminders = () => {
      const now = Date.now();
      const soonTasks = assignments.filter((a) => {
        if (completedIds.includes(a.id)) return false;
        if (prefs.reminded24hIds.includes(a.id)) return false;
        if (!matchesStudentScope(userProfile, userRole, a)) return false;
        const dueMs = Number(a.dueAtMillis) || 0;
        return dueMs > now && dueMs - now <= 24 * 60 * 60 * 1000;
      });
      if (soonTasks.length === 0) return;

      const newlyReminded = soonTasks.map((t) => t.id);
      setPrefs((p) => ({
        ...p,
        reminded24hIds: Array.from(new Set([...(p.reminded24hIds || []), ...newlyReminded]))
      }));

      if (prefs.soundEnabled) {
        playUniCoreChime();
      }

      soonTasks.slice(0, 2).forEach((t) => {
        const msg = `${strings.dueSoonBadge}: ${t.title}`;
        onShowToast(msg);
        if (
          prefs.desktopNotificationsEnabled &&
          typeof Notification !== 'undefined' &&
          Notification.permission === 'granted'
        ) {
          new Notification(t.title, {
            body: `${strings.dueSoonBadge} • ${new Date(t.dueAtMillis).toLocaleString()}`,
            icon: '/assets/icon.png'
          });
        }
      });
    };

    checkDueReminders();
    const id = setInterval(checkDueReminders, 60_000);
    return () => clearInterval(id);
  }, [
    isBlockedNonSuper,
    assignments,
    userProfile,
    userRole,
    prefs.reminded24hIds,
    prefs.soundEnabled,
    prefs.desktopNotificationsEnabled,
    strings.dueSoonBadge
  ]);

  const pomodoroFocusSec = Math.max(60, (Number(systemSettings?.pomodoroFocusMinutes) || 25) * 60);
  const pomodoroBreakSec = Math.max(60, (Number(systemSettings?.pomodoroBreakMinutes) || 5) * 60);

  useEffect(() => {
    try {
      localStorage.setItem(POMODORO_KEY, JSON.stringify(pomodoroState));
    } catch {
      // Non-fatal
    }
  }, [pomodoroState]);

  useEffect(() => {
    const prev = prevPomodoroBoundsRef.current;
    if (prev.focusSec === pomodoroFocusSec && prev.breakSec === pomodoroBreakSec) return;
    prevPomodoroBoundsRef.current = { focusSec: pomodoroFocusSec, breakSec: pomodoroBreakSec };
    setPomodoroState((state) => {
      if (state.running) return state;
      const oldFull = state.phase === 'BREAK' ? prev.breakSec : prev.focusSec;
      const newFull = state.phase === 'BREAK' ? pomodoroBreakSec : pomodoroFocusSec;
      if (state.remainingSeconds === oldFull || state.remainingSeconds <= 0) {
        return { ...state, remainingSeconds: newFull };
      }
      return state;
    });
  }, [pomodoroFocusSec, pomodoroBreakSec]);

  useEffect(() => {
    if (!pomodoroState.running) return undefined;
    const tick = () => {
      const left = Math.max(0, Math.ceil((pomodoroState.endAtMs - Date.now()) / 1000));
      if (left <= 0) {
        if (prefs.soundEnabled) {
          playUniCoreChime();
        }
        if (
          prefs.desktopNotificationsEnabled &&
          typeof Notification !== 'undefined' &&
          Notification.permission === 'granted'
        ) {
          new Notification(strings.pomodoroTitle, {
            body: strings.pomodoroCompletedToast,
            icon: '/assets/icon.png'
          });
        }
        onShowToast(strings.pomodoroCompletedToast);
        setPomodoroState((prev) => {
          const nextPhase = prev.phase === 'FOCUS' ? 'BREAK' : 'FOCUS';
          return {
            phase: nextPhase,
            running: false,
            endAtMs: 0,
            remainingSeconds: nextPhase === 'FOCUS' ? pomodoroFocusSec : pomodoroBreakSec
          };
        });
      } else {
        setPomodoroState((prev) =>
          prev.running && prev.remainingSeconds !== left ? { ...prev, remainingSeconds: left } : prev
        );
      }
    };
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [
    pomodoroState.running,
    pomodoroState.endAtMs,
    pomodoroFocusSec,
    pomodoroBreakSec,
    prefs.soundEnabled,
    prefs.desktopNotificationsEnabled,
    strings.pomodoroTitle,
    strings.pomodoroCompletedToast
  ]);

  useEffect(() => {
    const id = setInterval(() => {
      const rid = currentRoundId(Date.now());
      if (rid > lastRoundRef.current) {
        lastRoundRef.current = rid;
        if (prefs.soundEnabled) {
          playUniCoreChime();
        }
        onShowToast(strings.newRoundReadyBadge);
      }
    }, 30_000);
    return () => clearInterval(id);
  }, [prefs.soundEnabled, strings.newRoundReadyBadge]);

  useEffect(() => {
    if (!activeLecture?.id) return;
    const updated = lectures.find((l) => l.id === activeLecture.id);
    if (!updated || updated.status === 'ended') {
      setActiveLecture(null);
      onShowToast(strings.lectureEndedToast);
    } else if (
      updated.roomName !== activeLecture.roomName ||
      updated.status !== activeLecture.status
    ) {
      setActiveLecture(updated);
    }
  }, [lectures, activeLecture, strings.lectureEndedToast, onShowToast]);

  const handleStartPomodoro = () => {
    setPomodoroState((prev) => {
      const baseSec =
        prev.remainingSeconds > 0
          ? prev.remainingSeconds
          : prev.phase === 'BREAK'
            ? pomodoroBreakSec
            : pomodoroFocusSec;
      return {
        ...prev,
        running: true,
        endAtMs: Date.now() + baseSec * 1000,
        remainingSeconds: baseSec
      };
    });
  };

  const handlePausePomodoro = () => {
    setPomodoroState((prev) => {
      if (!prev.running) return prev;
      const left = Math.max(0, Math.ceil((prev.endAtMs - Date.now()) / 1000));
      return {
        ...prev,
        running: false,
        endAtMs: 0,
        remainingSeconds: left
      };
    });
  };

  const handleResetPomodoro = () => {
    setPomodoroState({
      phase: 'FOCUS',
      running: false,
      endAtMs: 0,
      remainingSeconds: pomodoroFocusSec
    });
  };

  const handleSwitchPomodoroPhase = (isFocusPhase) => {
    const nextPhase = isFocusPhase ? 'FOCUS' : 'BREAK';
    setPomodoroState({
      phase: nextPhase,
      running: false,
      endAtMs: 0,
      remainingSeconds: isFocusPhase ? pomodoroFocusSec : pomodoroBreakSec
    });
  };

  const handleFunProgressUpdated = (nextFunState) => {
    if (userRole !== 'STUDENT' || !userProfile || !nextFunState) return;
    syncMyLeaderboardEntry(db, auth, userProfile, {
      totalXp: nextFunState.totalXp,
      streakCount: nextFunState.streakCount,
      roundsCompleted: nextFunState.roundsCompleted,
      lastRoundId: nextFunState.lastCompletedRoundId
    }).catch(() => {});
  };

  const handleJoinLecture = (lecture) => {
    if (!lecture) return;
    const lecSection = lecture.sectionName || lecture.section || 'ALL';
    if (
      userRole === 'STUDENT' &&
      !sectionsMatch(userProfile?.sectionKey || userProfile?.sectionName, lecSection)
    ) {
      onShowToast(strings.sectionMismatchLectureError);
      return;
    }
    recordLectureAttendance(db, auth, lecture).catch(() => {});
    setActiveLecture(lecture);
  };

  const handleNavigateFromNotification = (notif) => {
    const allowed = new Set([
      'HOME',
      'COURSES',
      'CHALLENGES',
      'DUE',
      'CAMPUS',
      'CHAT',
      ...(userRole !== 'STUDENT' ? ['STUDENTS'] : []),
      'AI_TUTOR',
      'ACCOUNT'
    ]);
    let dest = notif?.targetRoute && allowed.has(notif.targetRoute) ? notif.targetRoute : null;
    if (!dest) {
      switch (notif?.category) {
        case 'LECTURE':
        case 'ZOOM':
          dest = 'CAMPUS';
          break;
        case 'ASSIGNMENT':
        case 'GRADE':
          dest = 'DUE';
          break;
        case 'QUIZ':
        case 'CHALLENGE':
          dest = 'CHALLENGES';
          break;
        case 'COURSE':
          dest = 'COURSES';
          break;
        case 'CHAT':
          dest = 'CHAT';
          break;
        default:
          dest = 'HOME';
      }
    }
    setTab(dest);
    setShowNotifications(false);
  };

  if (isBlockedNonSuper) {
    return (
      <div className="auth-page">
        <div className="m3-card accent-error" style={{ maxWidth: '460px', alignItems: 'center', textAlign: 'center', padding: '28px' }}>
          {isTimedBannedNonSuper ? (
            <Clock size={48} style={{ color: 'var(--error)' }} />
          ) : (
            <Ban size={48} style={{ color: 'var(--error)' }} />
          )}
          <h2 style={{ margin: 0, color: 'var(--on-error-container)' }}>
            {isTimedBannedNonSuper ? strings.bannedGateTitle : strings.accountSuspendedTitle}
          </h2>
          {isTimedBannedNonSuper ? (
            <>
              {userProfile?.banReason ? (
                <p style={{ margin: 0, color: 'var(--on-error-container)', fontWeight: 700 }}>
                  {userProfile.banReason}
                </p>
              ) : null}
              <p style={{ margin: 0, color: 'var(--on-error-container)', lineHeight: 1.55 }}>
                {strings.bannedUntilLabel}: {new Date(banUntilMillis).toLocaleString()}
              </p>
            </>
          ) : (
            <p style={{ margin: 0, color: 'var(--on-error-container)', lineHeight: 1.55 }}>
              {strings.accountSuspendedBody}
            </p>
          )}
          <button type="button" className="btn btn-primary" style={{ width: '100%' }} onClick={() => signOutUnified(auth)}>
            <LogOut size={17} />
            <span>{strings.signOutAction}</span>
          </button>
        </div>
      </div>
    );
  }

  const unreadCount = scopedNotifications.filter((n) => !prefs.readNotificationIds.includes(n.id)).length;
  const roleLabel =
    userRole === 'SUPER_ADMIN'
      ? strings.roleSuperAdmin
      : userRole === 'ADMIN'
        ? strings.roleAdmin
        : userRole === 'DOCTOR'
          ? strings.roleDoctor
          : strings.roleStudent;

  const needsMandatoryPlacement =
    Boolean(userProfile) &&
    userRole === 'STUDENT' &&
    (!userProfile.placementCompleted || !userProfile.academicYear || !userProfile.sectionName);

  const navItems = [
    { id: 'HOME', label: strings.navHome, icon: Home },
    { id: 'COURSES', label: strings.navCourses, icon: School },
    { id: 'CHALLENGES', label: strings.navChallenges, icon: Trophy },
    { id: 'DUE', label: strings.navDue, icon: ClipboardList },
    { id: 'CAMPUS', label: strings.navCampus, icon: CalendarDays },
    { id: 'CHAT', label: strings.navChat, icon: MessageSquare },
    ...(userRole !== 'STUDENT' ? [{ id: 'STUDENTS', label: strings.navStudents, icon: Users }] : []),
    { id: 'AI_TUTOR', label: strings.navTutor, icon: Sparkles },
    { id: 'ACCOUNT', label: strings.navProfile, icon: User }
  ];

  const primaryBottomTabs = [
    { id: 'HOME', label: strings.navHome, icon: Home },
    { id: 'COURSES', label: strings.navCourses, icon: School },
    { id: 'CHALLENGES', label: strings.navChallenges, icon: Trophy },
    { id: 'ACCOUNT', label: strings.navProfile, icon: User }
  ];

  const userInitials = useMemo(() => {
    const parts = String(userProfile?.displayName || currentUser?.displayName || 'U').trim().split(/\s+/).filter(Boolean);
    if (parts.length >= 2) return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
    return String(parts[0] || 'U').slice(0, 2).toUpperCase();
  }, [userProfile?.displayName, currentUser?.displayName]);

  const firstName = useMemo(() => {
    const raw = String(userProfile?.displayName || currentUser?.displayName || '').trim();
    return raw.split(/\s+/)[0] || strings.appName;
  }, [userProfile?.displayName, currentUser?.displayName, strings.appName]);

  const menuDestinations = [
    { id: 'ACCOUNT', label: strings.navProfile, icon: Settings },
    { id: 'DUE', label: strings.navDue, icon: ClipboardList },
    { id: 'CAMPUS', label: strings.navCampus, icon: CalendarDays },
    { id: 'CHAT', label: strings.navChat, icon: MessageSquare },
    ...(userRole !== 'STUDENT' ? [{ id: 'STUDENTS', label: strings.navStudents, icon: Users }] : []),
    { id: 'AI_TUTOR', label: strings.navTutor, icon: Sparkles }
  ];

  return (
    <div className="unicore-app-shell">
      <header className="unicore-topbar">
        <div className="topbar-brand" style={{ minWidth: 0, flex: 1 }}>
          <button
            type="button"
            className="top-action-circle"
            onClick={() => {
              setShowTopMenu(false);
              setTab('ACCOUNT');
            }}
            title={strings.navProfile}
            style={{
              background: 'linear-gradient(135deg, var(--violet-card), var(--surface-elevated))',
              borderColor: 'rgba(245, 158, 11, 0.45)',
              color: 'var(--amber)',
              fontWeight: 800,
              fontSize: '0.82rem',
              flexShrink: 0
            }}
          >
            {userInitials}
          </button>
          <UniCoreEmblem size={32} showHalo={false} />
          <div style={{ display: 'flex', flexDirection: 'column', gap: '2px', minWidth: 0 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
              <span
                style={{
                  fontWeight: 800,
                  fontSize: '0.96rem',
                  color: 'var(--text-primary)',
                  whiteSpace: 'nowrap'
                }}
              >
                {`${strings.welcomeGreetingPrefix} ${firstName}`}
              </span>
              <span className="topbar-role-pill">{roleLabel}</span>
            </div>
            {(userProfile?.departmentName || userProfile?.academicYear || userProfile?.sectionName || userProfile?.studentCode) ? (
              <span
                style={{
                  fontSize: '0.74rem',
                  color: 'var(--text-secondary)',
                  fontWeight: 600,
                  whiteSpace: 'normal',
                  lineHeight: 1.35
                }}
              >
                {[
                  userProfile.departmentName,
                  userProfile.academicYear,
                  userProfile.sectionName,
                  userProfile.studentCode ? `#${userProfile.studentCode}` : null
                ]
                  .filter(Boolean)
                  .join(' • ')}
              </span>
            ) : null}
          </div>
        </div>

        <div className="topbar-actions" style={{ flexShrink: 0 }}>
          <button
            type="button"
            className="top-action-circle"
            onClick={() => {
              setShowTopMenu(false);
              setShowNotifications(true);
            }}
            title={strings.notificationsTitle}
            aria-label={strings.notificationsTitle}
          >
            <Bell size={18} />
            {unreadCount > 0 ? <span className="badge-dot">{unreadCount > 9 ? '9+' : unreadCount}</span> : null}
          </button>

          <div className="topbar-menu-wrap">
            <button
              type="button"
              className="top-action-circle"
              onClick={() => setShowTopMenu((prev) => !prev)}
              title={strings.menuSettingsLabel}
              aria-label={strings.menuSettingsLabel}
            >
              <Menu size={18} />
            </button>
            {showTopMenu ? (
              <div className="topbar-menu-dropdown" role="menu">
                {menuDestinations.map((dest) => {
                  const DestIcon = dest.icon;
                  return (
                    <button
                      key={dest.id}
                      type="button"
                      className="topbar-menu-item"
                      role="menuitem"
                      onClick={() => {
                        setTab(dest.id);
                        setShowTopMenu(false);
                      }}
                    >
                      <DestIcon size={16} style={{ color: 'var(--gold)' }} />
                      <span>{dest.label}</span>
                    </button>
                  );
                })}
                <button
                  type="button"
                  className="topbar-menu-item"
                  role="menuitem"
                  disabled={isForceRefreshing}
                  onClick={() => {
                    setShowTopMenu(false);
                    handleForceRefreshCache();
                  }}
                >
                  <RefreshCw size={16} style={{ color: 'var(--gold)' }} />
                  <span>{strings.forceRefreshAction}</span>
                </button>
                {userRole === 'SUPER_ADMIN' ? (
                  <button
                    type="button"
                    className="topbar-menu-item"
                    role="menuitem"
                    onClick={() => {
                      setShowTopMenu(false);
                      setShowDiagnostics(true);
                    }}
                  >
                    <Activity size={16} style={{ color: 'var(--gold)' }} />
                    <span>{strings.openDiagnosticsAction}</span>
                  </button>
                ) : null}
              </div>
            ) : null}
          </div>
        </div>
      </header>

      <div className="unicore-body">
        <aside className="unicore-rail">
          {navItems.map((item) => {
            const IconComp = item.icon;
            return (
              <button
                key={item.id}
                type="button"
                className={`rail-item ${tab === item.id ? 'active' : ''}`}
                onClick={() => setTab(item.id)}
              >
                <IconComp size={20} />
                <span>{item.label}</span>
              </button>
            );
          })}
        </aside>

        <main className="unicore-content-wrap">
          <div className="unicore-content">
            {tab === 'HOME' ? (
              <HomeDashboardView
                strings={strings}
                language={prefs.language}
                userRole={userRole}
                userProfile={userProfile}
                systemSettings={systemSettings}
                courses={courses}
                assignments={assignments}
                submissions={submissions}
                quizzes={quizzes}
                attempts={attempts}
                scheduleItems={scheduleItems}
                scheduleTimetableBundles={timetableState.bundles}
                lectures={lectures}
                lectureAttendances={lectureAttendances}
                attendanceSessions={attendanceSessions}
                attendanceRecords={attendanceRecords}
                onJoinLecture={handleJoinLecture}
                onOpenQrScanner={() => setShowStudentQrModal(true)}
                onNavigateTab={setTab}
              />
            ) : null}

            {tab === 'COURSES' ? (
              <CoursesView
                strings={strings}
                db={db}
                auth={auth}
                userRole={userRole}
                userProfile={userProfile}
                systemSettings={systemSettings}
                courses={courses}
                departments={departments}
                assignments={assignments}
                quizzes={quizzes}
                attempts={attempts}
                attendanceSessions={attendanceSessions}
                attendanceRecords={attendanceRecords}
                driveFolders={driveFolders}
                driveFiles={driveFiles}
                isDriveRefreshing={isDriveRefreshing}
                downloadedDriveIds={downloadedDriveIds}
                downloadingOfflineIds={downloadingOfflineIds}
                isBatchDownloadingOffline={isBatchDownloadingOffline}
                onRefreshDrive={() => refreshDriveNow(driveFolders, true)}
                onSaveDriveOffline={handleSaveDriveOffline}
                onRemoveDriveOffline={handleRemoveDriveOffline}
                onDownloadAllOffline={handleDownloadAllOffline}
                onMarkDriveDownloaded={markDriveDownloaded}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'DUE' ? (
              <AssignmentsView
                strings={strings}
                db={db}
                auth={auth}
                userRole={userRole}
                userProfile={userProfile}
                departments={departments}
                courses={courses}
                assignments={assignments}
                submissions={submissions}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'CAMPUS' ? (
              <CampusHubView
                strings={strings}
                language={prefs.language}
                db={db}
                auth={auth}
                userRole={userRole}
                userProfile={userProfile}
                systemSettings={systemSettings}
                departments={departments}
                academicSections={academicSections}
                courses={courses}
                scheduleItems={scheduleItems}
                assignments={assignments}
                lectures={lectures}
                lectureAttendances={lectureAttendances}
                attendanceSessions={attendanceSessions}
                instructions={instructions}
                pomodoroState={pomodoroState}
                onStartPomodoro={handleStartPomodoro}
                onPausePomodoro={handlePausePomodoro}
                onResetPomodoro={handleResetPomodoro}
                onJoinLecture={handleJoinLecture}
                onOpenQrScanner={() => setShowStudentQrModal(true)}
                onStartAttendanceQr={async (opts) => {
                  try {
                    const session = await startAttendanceSession(db, auth, opts);
                    setActiveHostSessionId(session.id);
                  } catch (err) {
                    onShowToast(safeUserErrorMessage(err, 'Could not start QR attendance.'));
                  }
                }}
                onOpenAttendanceSession={(session) => {
                  if (session?.id) setActiveHostSessionId(session.id);
                }}
                onDeleteAttendanceSession={async (session) => {
                  try {
                    await deleteAttendanceSessionAsSuperAdmin(db, auth, session);
                    if (activeHostSessionId === session.id) {
                      setActiveHostSessionId(null);
                    }
                    onShowToast(strings.sessionDeletedToast);
                  } catch (err) {
                    onShowToast(safeUserErrorMessage(err, 'Could not delete attendance session.'));
                  }
                }}
                timetableState={timetableState}
                onRefreshTimetable={async () => {
                  await loadTimetableBundles(true);
                  onShowToast(strings.liveServerBadge);
                }}
                onPublishTimetable={async (payload) => {
                  const matchedDept = departments.find(
                    (d) => d.name && payload.departmentName && departmentsMatch(d.name, payload.departmentName)
                  );
                  await publishScheduleTimetableAsSuperAdmin(db, auth, {
                    ...payload,
                    timetableId: payload.timetableId || payload.id,
                    departmentId: matchedDept?.id || null,
                    updatedByName: userProfile?.displayName || 'Super Admin',
                    published: true
                  });
                  await loadTimetableBundles(true);
                  onShowToast(strings.publishTimetableAction);
                }}
                onDeleteTimetable={async (timetableId) => {
                  await deleteScheduleTimetableAsSuperAdmin(db, auth, timetableId);
                  await loadTimetableBundles(true);
                  onShowToast(strings.deleteTimetableAction);
                }}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'CHALLENGES' ? (
              <ChallengesView
                strings={strings}
                language={prefs.language}
                clients={clients}
                db={db}
                auth={auth}
                userRole={userRole}
                userProfile={userProfile}
                systemSettings={systemSettings}
                departments={departments}
                courses={courses}
                driveFiles={driveFiles}
                quizzes={quizzes}
                attempts={attempts}
                challengeQuestions={challengeQuestions}
                leaderboardEntries={leaderboardEntries}
                pomodoroState={pomodoroState}
                onStartPomodoro={handleStartPomodoro}
                onPausePomodoro={handlePausePomodoro}
                onResetPomodoro={handleResetPomodoro}
                onSwitchPomodoroPhase={handleSwitchPomodoroPhase}
                onFunProgressUpdated={handleFunProgressUpdated}
                onQuizActiveChange={setIsTakingQuiz}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'CHAT' ? (
              <ChatView
                strings={strings}
                db={db}
                auth={auth}
                currentUserId={uid}
                userRole={userRole}
                userProfile={userProfile}
                departments={departments}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'STUDENTS' && userRole !== 'STUDENT' ? (
              <StudentsDirectoryView
                strings={strings}
                userRole={userRole}
                userProfile={userProfile}
                systemSettings={systemSettings}
                usersDirectory={usersDirectory}
                courses={courses}
                assignments={assignments}
                submissions={submissions}
                quizzes={quizzes}
                attempts={attempts}
                lectures={lectures}
                lectureAttendances={lectureAttendances}
                attendanceSessions={attendanceSessions}
                attendanceRecords={attendanceRecords}
              />
            ) : null}

            {tab === 'AI_TUTOR' ? (
              <AiTutorView
                strings={strings}
                language={prefs.language}
                clients={clients}
                userProfile={userProfile}
                systemSettings={systemSettings}
                courses={courses}
                driveFiles={driveFiles}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'ACCOUNT' ? (
              <AccountConsoleView
                strings={strings}
                db={db}
                auth={auth}
                currentUserId={uid}
                userRole={userRole}
                userProfile={userProfile}
                systemSettings={systemSettings}
                language={prefs.language}
                themeMode={prefs.themeMode}
                desktopNotificationsEnabled={prefs.desktopNotificationsEnabled}
                soundEnabled={prefs.soundEnabled}
                onSetLanguage={(language) => setPrefs((p) => ({ ...p, language }))}
                onSetThemeMode={(themeMode) => setPrefs((p) => ({ ...p, themeMode }))}
                onSetDesktopNotifications={(desktopNotificationsEnabled) =>
                  setPrefs((p) => ({ ...p, desktopNotificationsEnabled }))
                }
                onSetSoundEnabled={(soundEnabled) => setPrefs((p) => ({ ...p, soundEnabled }))}
                onTestSound={() => playUniCoreChime()}
                onOpenPlacementModal={() => setShowPlacementModal(true)}
                onForceRefreshCache={handleForceRefreshCache}
                isRefreshingCache={isForceRefreshing}
                onOpenDiagnostics={() => setShowDiagnostics(true)}
                departments={departments}
                academicSections={academicSections}
                courses={courses}
                usersDirectory={usersDirectory}
                studentRoster={studentRoster}
                roleInvites={roleInvites}
                supportMessages={supportMessages}
                auditLogs={auditLogs}
                onClientsUpdated={onClientsUpdated}
                onSignOut={() => signOutUnified(auth)}
                onShowToast={onShowToast}
              />
            ) : null}
            {tab === 'HOME' ? (
              <CreditsBanner systemSettings={systemSettings} placement="HOME" />
            ) : null}
            {tab === 'COURSES' ? (
              <CreditsBanner systemSettings={systemSettings} placement="COURSES" />
            ) : null}
            {tab === 'CHALLENGES' && !isTakingQuiz ? (
              <CreditsBanner systemSettings={systemSettings} placement="CHALLENGES" />
            ) : null}
            {tab === 'ACCOUNT' ? (
              <CreditsBanner systemSettings={systemSettings} placement="PROFILE" />
            ) : null}
          </div>
        </main>
      </div>

      <nav className="unicore-bottom-nav">
        {primaryBottomTabs.map((item) => {
          const IconComp = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              className={`bottom-nav-item ${tab === item.id ? 'active' : ''}`}
              onClick={() => setTab(item.id)}
            >
              <IconComp size={19} />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {((needsMandatoryPlacement || showPlacementModal) &&
        (userRole !== 'STUDENT' ||
          !userProfile?.placementCompleted ||
          !userProfile?.academicYear ||
          !userProfile?.sectionName)) ? (
        <PlacementModal
          strings={strings}
          db={db}
          auth={auth}
          departments={departments}
          academicSections={academicSections}
          userProfile={userProfile}
          canDismiss={!needsMandatoryPlacement}
          onClose={() => setShowPlacementModal(false)}
          onSaved={(savedPatch) => {
            setUserProfile((prev) => ({
              ...(prev || { userId: uid, role: userRole }),
              ...savedPatch
            }));
            setShowPlacementModal(false);
            setTab('HOME');
          }}
          onShowToast={onShowToast}
        />
      ) : null}

      {showNotifications ? (
        <NotificationsDrawer
          strings={strings}
          db={db}
          auth={auth}
          userRole={userRole}
          userProfile={userProfile}
          departments={departments}
          notifications={scopedNotifications}
          readIds={prefs.readNotificationIds}
          onMarkRead={(id) =>
            setPrefs((p) => ({
              ...p,
              readNotificationIds: p.readNotificationIds.includes(id)
                ? p.readNotificationIds
                : [...p.readNotificationIds, id]
            }))
          }
          onMarkAllRead={(ids) =>
            setPrefs((p) => ({
              ...p,
              readNotificationIds: Array.from(new Set([...p.readNotificationIds, ...ids]))
            }))
          }
          onNavigateFromNotification={handleNavigateFromNotification}
          onClose={() => setShowNotifications(false)}
          onShowToast={onShowToast}
        />
      ) : null}

      {activeLecture ? (
        <LiveLectureModal
          lecture={activeLecture}
          userProfile={userProfile}
          userRole={userRole}
          systemSettings={systemSettings}
          strings={strings}
          canRestartRoom={userRole !== 'STUDENT'}
          onRestartRoom={async (lec) => {
            try {
              await regenerateLectureRoom(db, auth, lec);
              onShowToast(strings.roomRestartedToast);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not restart room.'));
            }
          }}
          onLeave={() => setActiveLecture(null)}
        />
      ) : null}

      {activeHostSessionId ? (
        <HostAttendanceQrModal
          session={attendanceSessions.find((s) => s.id === activeHostSessionId) || null}
          records={activeSessionRecords}
          t={strings}
          onRotateToken={async (session) => {
            try {
              await rotateAttendanceToken(db, session);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not rotate QR code.'));
            }
          }}
          onManualAdd={async (session, code, name, status) => {
            try {
              await upsertManualAttendanceRecord(db, auth, {
                session,
                rawStudentCode: code,
                rawStudentName: name,
                status
              });
              onShowToast(`${strings.manualCheckInAction}: ${name}`);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not record manual attendance.'));
            }
          }}
          onEndSession={async (session, count, archiveName) => {
            try {
              await endAttendanceSession(db, auth, session, count, archiveName);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not close attendance session.'));
            }
          }}
          onResolveHostEmail={(session) => fetchUserEmailForReport(db, session?.hostUid || uid)}
          onClose={() => setActiveHostSessionId(null)}
        />
      ) : null}

      {showStudentQrModal ? (
        <StudentQrScannerModal
          t={strings}
          onQrScanned={async (rawPayload) => {
            try {
              await submitQrAttendanceCheckIn(db, auth, rawPayload, userProfile);
              setShowStudentQrModal(false);
              onShowToast(strings.attendedBadge);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not record QR attendance.'));
            }
          }}
          onClose={() => setShowStudentQrModal(false)}
        />
      ) : null}

      {userRole === 'SUPER_ADMIN' && quotaStats.testModeEnabled && !activeLecture && !isTakingQuiz ? (
        <SuperAdminTestModeHud
          stats={quotaStats}
          onOpenDiagnostics={() => setShowDiagnostics(true)}
          onReset={() => resetQuotaStats()}
          onDisable={() => setTestModeEnabled(false)}
        />
      ) : null}

      {userRole === 'SUPER_ADMIN' && showDiagnostics ? (
        <SuperAdminDiagnosticsPanel
          strings={strings}
          language={prefs.language}
          db={db}
          auth={auth}
          systemSettings={systemSettings}
          onApplyBestJitsiServer={async (recommendedPrimary, recommendedFallback) => {
            try {
              await updateSystemSettingsAsSuperAdmin(db, auth, {
                dailyAiLimit: systemSettings?.dailyAiLimitPerUser ?? 20,
                dailyWriteLimit: systemSettings?.dailyWriteLimitPerUser ?? 100,
                aiEnabled: systemSettings?.aiEnabled ?? true,
                zeroCostLockActive: systemSettings?.zeroCostLockActive ?? false,
                tutorialVideoTitle: systemSettings?.tutorialVideoTitle ?? '',
                tutorialVideoUrl: systemSettings?.tutorialVideoUrl ?? '',
                scheduleImportUrl: systemSettings?.scheduleImportUrl ?? '',
                pomodoroFocusMinutes: systemSettings?.pomodoroFocusMinutes ?? 25,
                pomodoroBreakMinutes: systemSettings?.pomodoroBreakMinutes ?? 5,
                showAttendanceInProgress: systemSettings?.showAttendanceInProgress !== false,
                progressAttendanceWeight: systemSettings?.progressAttendanceWeight ?? 25,
                jitsiDomain: recommendedPrimary,
                jitsiFallbackDomain: recommendedFallback,
                footerDevelopedBy: systemSettings?.footerDevelopedBy ?? '',
                footerPoweredBy: systemSettings?.footerPoweredBy ?? '',
                footerDirectedBy: systemSettings?.footerDirectedBy ?? '',
                creditsTypewriterEnabled: systemSettings?.creditsTypewriterEnabled !== false,
                creditsPlacements: Array.isArray(systemSettings?.creditsPlacements)
                  ? systemSettings.creditsPlacements
                  : ['ALL']
              });
              onShowToast(`${strings.applyBestServerAction}: ${recommendedPrimary}`);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not apply Jitsi server settings.'));
            }
          }}
          onClose={() => setShowDiagnostics(false)}
        />
      ) : null}
    </div>
  );
}
