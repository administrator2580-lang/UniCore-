import React, { useEffect, useMemo, useRef, useState } from 'react';
import { onAuthStateChanged } from 'firebase/auth';
import {
  Ban,
  Bell,
  CalendarDays,
  ClipboardList,
  Clock,
  FolderKanban,
  GraduationCap,
  Home,
  LogOut,
  MessageSquare,
  Moon,
  School,
  Sparkles,
  Sun,
  SunMoon,
  Trophy,
  User,
  Users
} from 'lucide-react';
import { getFirebaseClients, signOutUnified } from './firebase/config';
import {
  ensureUserSessionProfile,
  getCachedUserRole,
  matchesNotificationScope,
  matchesStudentScope,
  normalizeUserRole,
  subscribeAssignments,
  subscribeAuditLogs,
  subscribeCourses,
  subscribeDepartments,
  subscribeDriveFolders,
  subscribeInstructions,
  subscribeNotifications,
  subscribeQuizAttempts,
  subscribeQuizzes,
  subscribeRoleInvites,
  subscribeScheduleItems,
  subscribeSupportMessages,
  subscribeSystemSettings,
  subscribeUserProfile,
  subscribeUsersDirectory,
  subscribeVerifiedFiles,
  subscribeZoomSessions
} from './data/firestoreService';
import { stringsFor } from './i18n/strings';
import { safeUserErrorMessage } from './security/validators';
import { playUniCoreChime } from './utils/soundPlayer';
import AuthView from './components/AuthView';
import HomeDashboardView from './components/HomeDashboardView';
import CoursesView from './components/CoursesView';
import AssignmentsView from './components/AssignmentsView';
import CampusHubView from './components/CampusHubView';
import ChallengesView from './components/ChallengesView';
import PlacementModal from './components/PlacementModal';
import AiTutorView from './components/AiTutorView';
import FilesVaultView from './components/FilesVaultView';
import AccountConsoleView from './components/AccountConsoleView';
import ChatView from './components/ChatView';
import NotificationsDrawer from './components/NotificationsDrawer';
import StudentsDirectoryView from './components/StudentsDirectoryView';
import { UniCoreEmblem, UniCoreWordmark } from './components/UniCoreLogo';

const PREFS_KEY = 'unicore_prefs_v1';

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
          onCycleTheme={cycleTheme}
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
  onCycleTheme,
  onShowToast
}) {
  const { auth, db } = clients;
  const uid = currentUser.uid;
  const [nowMs, setNowMs] = useState(() => Date.now());

  const [tab, setTab] = useState('HOME');
  const [showNotifications, setShowNotifications] = useState(false);
  const [showPlacementModal, setShowPlacementModal] = useState(false);

  const [userRole, setUserRole] = useState(() => normalizeUserRole(getCachedUserRole(uid) || 'STUDENT'));
  const [userProfile, setUserProfile] = useState(null);
  const [systemSettings, setSystemSettings] = useState({
    dailyAiLimitPerUser: 20,
    dailyWriteLimitPerUser: 100,
    aiEnabled: true,
    zeroCostLockActive: false
  });
  const [courses, setCourses] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [assignments, setAssignments] = useState([]);
  const [scheduleItems, setScheduleItems] = useState([]);
  const [zoomSessions, setZoomSessions] = useState([]);
  const [instructions, setInstructions] = useState([]);
  const [driveFolders, setDriveFolders] = useState([]);
  const [driveFoldersLoaded, setDriveFoldersLoaded] = useState(false);
  const [driveFiles, setDriveFiles] = useState(() => {
    try {
      const raw = localStorage.getItem('unicore_drive_index_v1');
      const parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  });
  const [isDriveRefreshing, setIsDriveRefreshing] = useState(false);
  const [downloadedDriveIds, setDownloadedDriveIds] = useState(() => new Set());
  const [downloadingOfflineIds, setDownloadingOfflineIds] = useState(() => new Set());
  const [isBatchDownloadingOffline, setIsBatchDownloadingOffline] = useState(false);
  const [quizzes, setQuizzes] = useState([]);
  const [attempts, setAttempts] = useState([]);
  const [files, setFiles] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [supportMessages, setSupportMessages] = useState([]);
  const [usersDirectory, setUsersDirectory] = useState([]);
  const [roleInvites, setRoleInvites] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);

  const seenNotifsRef = useRef({ initialized: false, ids: new Set() });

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
    ensureUserSessionProfile(db, auth)
      .then((role) => {
        if (active) setUserRole(role);
      })
      .catch((err) => onShowToast(safeUserErrorMessage(err, 'Unable to initialize profile.')));
    return () => {
      active = false;
    };
  }, [db, auth, uid]);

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

  useEffect(() => {
    if (isBlockedNonSuper) return undefined;
    const unsubs = [
      subscribeCourses(db, isAdmin, studentYear, setCourses, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync courses.'))),
      subscribeDepartments(db, setDepartments, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync departments.'))),
      subscribeAssignments(db, uid, isAdmin, studentYear, setAssignments, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync assignments.'))),
      subscribeScheduleItems(db, isAdmin, studentYear, setScheduleItems, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync schedule.'))),
      subscribeZoomSessions(db, isAdmin, studentYear, setZoomSessions, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync live sessions.'))),
      subscribeInstructions(db, isAdmin, studentYear, setInstructions, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync instructions.'))),
      subscribeDriveFolders(
        db,
        isAdmin,
        studentYear,
        (folders) => {
          setDriveFolders(folders);
          setDriveFoldersLoaded(true);
        },
        (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync study library.'))
      ),
      subscribeQuizzes(db, isAdmin, studentYear, setQuizzes, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync quizzes.'))),
      subscribeQuizAttempts(db, uid, isAdmin, setAttempts, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync quiz attempts.'))),
      subscribeVerifiedFiles(db, uid, setFiles, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync vault files.'))),
      subscribeNotifications(db, uid, isAdmin, studentYear, setNotifications, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync notifications.'))),
      subscribeSupportMessages(db, uid, userRole, setSupportMessages, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync support messages.')))
    ];
    if (isAdmin) {
      unsubs.push(subscribeUsersDirectory(db, setUsersDirectory, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync users directory.'))));
      unsubs.push(subscribeRoleInvites(db, setRoleInvites, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync role invites.'))));
    } else {
      setUsersDirectory([]);
      setRoleInvites([]);
    }
    if (userRole === 'SUPER_ADMIN') {
      unsubs.push(subscribeAuditLogs(db, setAuditLogs, (e) => onShowToast(safeUserErrorMessage(e, 'Unable to sync audit logs.'))));
    } else {
      setAuditLogs([]);
    }
    return () => unsubs.forEach((u) => u && u());
  }, [db, uid, userRole, isAdmin, isBlockedNonSuper, studentYear]);

  const refreshDriveNow = async (foldersToSync = driveFolders) => {
    if (!window.unicoreDesktop?.syncDriveFolders) return;
    if (!foldersToSync.length) {
      setDriveFiles([]);
      try { localStorage.removeItem('unicore_drive_index_v1'); } catch {}
      return;
    }
    setIsDriveRefreshing(true);
    try {
      const res = await window.unicoreDesktop.syncDriveFolders(foldersToSync);
      if (Array.isArray(res?.downloadedIds)) {
        setDownloadedDriveIds(new Set(res.downloadedIds));
      }
      if (res?.files?.length > 0) {
        setDriveFiles(res.files);
        try { localStorage.setItem('unicore_drive_index_v1', JSON.stringify(res.files)); } catch {}
      } else if (!res?.error) {
        setDriveFiles([]);
        try { localStorage.setItem('unicore_drive_index_v1', '[]'); } catch {}
      } else if (driveFiles.length === 0) {
        onShowToast('Unable to refresh study files.');
      }
    } catch (err) {
      if (driveFiles.length === 0) onShowToast(safeUserErrorMessage(err, 'Unable to refresh study files.'));
    } finally {
      setIsDriveRefreshing(false);
    }
  };

  useEffect(() => {
    if (!driveFoldersLoaded) return;
    refreshDriveNow(driveFolders);
  }, [driveFolders, driveFoldersLoaded]);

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
    { id: 'VAULT', label: strings.navFiles, icon: FolderKanban },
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

  return (
    <div className="unicore-app-shell">
      <header className="unicore-topbar">
        <div className="topbar-brand">
          <button
            type="button"
            className="top-action-circle"
            onClick={() => setTab('ACCOUNT')}
            title={strings.navProfile}
            style={{
              background: 'linear-gradient(135deg, var(--violet-card), var(--surface-elevated))',
              borderColor: 'rgba(245, 158, 11, 0.72)',
              color: 'var(--amber)',
              fontWeight: 800,
              fontSize: '0.82rem'
            }}
          >
            {userInitials}
          </button>
          <UniCoreEmblem size={32} showHalo={false} />
          <div style={{ display: 'flex', flexDirection: 'column', gap: '1px' }}>
            <UniCoreWordmark size="sm" />
            <span style={{ fontSize: '0.7rem', color: 'var(--text-secondary)', fontWeight: 600 }}>
              {roleLabel}
            </span>
          </div>
          {(userProfile?.academicYear || userProfile?.sectionName) ? (
            userRole === 'STUDENT' && userProfile?.placementCompleted ? (
              <span
                className="pill pill-secondary"
                style={{ minHeight: '28px', padding: '4px 10px', fontSize: '0.76rem' }}
              >
                <GraduationCap size={13} />
                <span>
                  {[userProfile.academicYear, userProfile.sectionName].filter(Boolean).join(' • ')}
                </span>
              </span>
            ) : (
              <button
                type="button"
                className="m3-chip"
                style={{ minHeight: '30px', padding: '4px 10px', fontSize: '0.76rem' }}
                onClick={() => setShowPlacementModal(true)}
              >
                <GraduationCap size={13} />
                <span>
                  {[userProfile.academicYear, userProfile.sectionName].filter(Boolean).join(' • ')}
                </span>
              </button>
            )
          ) : null}
        </div>

        <div className="topbar-actions">
          <button
            type="button"
            className="top-action-circle"
            style={{ fontWeight: 800, fontSize: '0.74rem', color: 'var(--amber)' }}
            onClick={() =>
              setPrefs((p) => ({
                ...p,
                language: p.language === 'ARABIC' ? 'ENGLISH' : 'ARABIC'
              }))
            }
            title={strings.languageLabel}
          >
            {strings.switchLanguageShort}
          </button>

          <button type="button" className="top-action-circle" onClick={onCycleTheme} title={strings.themeLabel}>
            {prefs.themeMode === 'SYSTEM' ? (
              <SunMoon size={18} />
            ) : prefs.themeMode === 'DARK' ? (
              <Moon size={18} />
            ) : (
              <Sun size={18} />
            )}
          </button>

          <button
            type="button"
            className="top-action-circle"
            onClick={() => setTab('DUE')}
            title={strings.navDue}
          >
            <ClipboardList size={18} />
          </button>

          <button
            type="button"
            className="top-action-circle"
            onClick={() => setShowNotifications(true)}
            title={strings.notificationsTitle}
          >
            <Bell size={18} />
            {unreadCount > 0 ? <span className="badge-dot">{unreadCount > 9 ? '9+' : unreadCount}</span> : null}
          </button>

          <button
            type="button"
            className="top-action-circle"
            onClick={() => setTab('ACCOUNT')}
            title={strings.navProfile}
          >
            <User size={18} />
          </button>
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
                courses={courses}
                assignments={assignments}
                quizzes={quizzes}
                attempts={attempts}
                scheduleItems={scheduleItems}
                zoomSessions={zoomSessions}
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
                courses={courses}
                departments={departments}
                assignments={assignments}
                quizzes={quizzes}
                attempts={attempts}
                driveFolders={driveFolders}
                driveFiles={driveFiles}
                isDriveRefreshing={isDriveRefreshing}
                downloadedDriveIds={downloadedDriveIds}
                downloadingOfflineIds={downloadingOfflineIds}
                isBatchDownloadingOffline={isBatchDownloadingOffline}
                onRefreshDrive={() => refreshDriveNow(driveFolders)}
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
                assignments={assignments}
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
                scheduleItems={scheduleItems}
                assignments={assignments}
                zoomSessions={zoomSessions}
                instructions={instructions}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'CHALLENGES' ? (
              <ChallengesView
                strings={strings}
                language={prefs.language}
                db={db}
                auth={auth}
                userRole={userRole}
                userProfile={userProfile}
                departments={departments}
                courses={courses}
                quizzes={quizzes}
                attempts={attempts}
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
                usersDirectory={usersDirectory}
                courses={courses}
                assignments={assignments}
                quizzes={quizzes}
                attempts={attempts}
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
                vaultFiles={files}
                onShowToast={onShowToast}
              />
            ) : null}

            {tab === 'VAULT' ? (
              <FilesVaultView
                strings={strings}
                db={db}
                auth={auth}
                files={files}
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
                departments={departments}
                courses={courses}
                usersDirectory={usersDirectory}
                roleInvites={roleInvites}
                supportMessages={supportMessages}
                auditLogs={auditLogs}
                onClientsUpdated={onClientsUpdated}
                onSignOut={() => signOutUnified(auth)}
                onShowToast={onShowToast}
              />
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
        (userRole !== 'STUDENT' || !userProfile?.placementCompleted)) ? (
        <PlacementModal
          strings={strings}
          db={db}
          auth={auth}
          departments={departments}
          userProfile={userProfile}
          canDismiss={!needsMandatoryPlacement}
          onClose={() => setShowPlacementModal(false)}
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
          onClose={() => setShowNotifications(false)}
          onShowToast={onShowToast}
        />
      ) : null}
    </div>
  );
}
