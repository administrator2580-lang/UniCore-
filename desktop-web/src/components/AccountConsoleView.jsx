import React, { useEffect, useMemo, useState } from 'react';
import {
  Activity,
  Ban,
  BellRing,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  Download,
  Edit3,
  FileSpreadsheet,
  Globe,
  GraduationCap,
  Headset,
  Image as ImageIcon,
  Layers,
  Link2Off,
  Lock,
  LogOut,
  Moon,
  Palette,
  Plus,
  RefreshCw,
  Reply,
  Search,
  Send,
  Server,
  Settings,
  Shield,
  ShieldAlert,
  Sun,
  SunMoon,
  Trash2,
  Upload,
  UserPlus,
  Users,
  Volume2,
  X
} from 'lucide-react';
import {
  getFirebaseRuntimeConfig,
  reinitializeFirebaseClients,
  saveFirebaseOverrideConfig
} from '../firebase/config';
import {
  bulkImportRoster,
  deleteAcademicSection,
  deleteRosterEntry,
  deleteSupportMessage,
  deleteUserAccountAsSuperAdmin,
  demoteAdminToStudent,
  demoteDoctorToStudent,
  demoteSuperAdminToAdmin,
  inviteAccountByEmail,
  normalizeUserRole,
  promoteUserToAdmin,
  promoteUserToDoctor,
  promoteUserToSuperAdmin,
  replyToSupportMessage,
  revokeInvite,
  sendSupportMessage,
  setUserAccountDisabled,
  setUserTimedBan,
  unlinkRosterClaim,
  updateDoctorScope,
  updateStudentPlacementAsSuperAdmin,
  updateSystemSettingsAsSuperAdmin,
  upsertAcademicSection,
  upsertRosterEntry
} from '../data/firestoreService';
import {
  downloadRosterTemplateXlsx,
  parseRosterRows,
  readSpreadsheetFile
} from '../utils/excelUtils';
/* global __UNICORE_IS_PROD__ */
import { safeUserErrorMessage } from '../security/validators';
import { sectionsMatch } from '../utils/arabicNormalize';

const DEFAULT_SECTION_CHIPS = ['سكشن 1', 'سكشن 2', 'سكشن 3', 'سكشن 4'];

export default function AccountConsoleView({
  strings,
  db,
  auth,
  currentUserId,
  userRole,
  userProfile,
  systemSettings,
  language,
  themeMode,
  desktopNotificationsEnabled,
  soundEnabled = true,
  onSetLanguage,
  onSetThemeMode,
  onSetDesktopNotifications,
  onSetSoundEnabled,
  onTestSound,
  onOpenPlacementModal,
  onForceRefreshCache = null,
  isRefreshingCache = false,
  onOpenDiagnostics = null,
  departments = [],
  academicSections = [],
  courses = [],
  usersDirectory,
  studentRoster = [],
  roleInvites,
  supportMessages,
  auditLogs,
  onClientsUpdated,
  onSignOut,
  onShowToast
}) {
  const [showAuditLogs, setShowAuditLogs] = useState(false);
  const [showInviteModal, setShowInviteModal] = useState(false);
  const [showComposeSupport, setShowComposeSupport] = useState(false);
  const [replyingTo, setReplyingTo] = useState(null);
  const [banTargetUser, setBanTargetUser] = useState(null);
  const [doctorScopeTarget, setDoctorScopeTarget] = useState(null); // { user, mode: 'PROMOTE' | 'EDIT' }
  const [placementEditTarget, setPlacementEditTarget] = useState(null);
  const [deleteTargetUser, setDeleteTargetUser] = useState(null);
  const [zoomImageUrl, setZoomImageUrl] = useState(null);
  const [showConnectionModal, setShowConnectionModal] = useState(false);
  const [userSearch, setUserSearch] = useState('');
  const [rosterSearch, setRosterSearch] = useState('');
  const [rosterModalEntry, setRosterModalEntry] = useState(null); // null | {} | existingEntry
  const [sectionModalTarget, setSectionModalTarget] = useState(null); // null | {} | existingSection
  const [importingRoster, setImportingRoster] = useState(false);

  const [aiEnabled, setAiEnabled] = useState(Boolean(systemSettings?.aiEnabled ?? true));
  const [zeroCostLock, setZeroCostLock] = useState(Boolean(systemSettings?.zeroCostLockActive ?? false));
  const [aiCap, setAiCap] = useState(String(systemSettings?.dailyAiLimitPerUser || 20));
  const [writeCap, setWriteCap] = useState(String(systemSettings?.dailyWriteLimitPerUser || 100));
  const [tutorialVideoTitle, setTutorialVideoTitle] = useState(systemSettings?.tutorialVideoTitle || '');
  const [tutorialVideoUrl, setTutorialVideoUrl] = useState(systemSettings?.tutorialVideoUrl || '');
  const [scheduleImportUrl, setScheduleImportUrl] = useState(systemSettings?.scheduleImportUrl || '');
  const [pomodoroFocusMinutes, setPomodoroFocusMinutes] = useState(
    String(systemSettings?.pomodoroFocusMinutes || 25)
  );
  const [pomodoroBreakMinutes, setPomodoroBreakMinutes] = useState(
    String(systemSettings?.pomodoroBreakMinutes || 5)
  );
  const [showAttendanceInProgress, setShowAttendanceInProgress] = useState(
    systemSettings?.showAttendanceInProgress !== false
  );
  const [progressAttendanceWeight, setProgressAttendanceWeight] = useState(
    String(systemSettings?.progressAttendanceWeight ?? 25)
  );
  const [jitsiDomain, setJitsiDomain] = useState(systemSettings?.jitsiDomain || 'meet.jit.si');
  const [jitsiFallbackDomain, setJitsiFallbackDomain] = useState(
    systemSettings?.jitsiFallbackDomain ?? 'meet.ffmuc.net'
  );
  const [footerDevelopedBy, setFooterDevelopedBy] = useState(systemSettings?.footerDevelopedBy || '');
  const [footerPoweredBy, setFooterPoweredBy] = useState(systemSettings?.footerPoweredBy || '');
  const [footerDirectedBy, setFooterDirectedBy] = useState(systemSettings?.footerDirectedBy || '');
  const [creditsTypewriterEnabled, setCreditsTypewriterEnabled] = useState(
    systemSettings?.creditsTypewriterEnabled !== false
  );
  const [creditsPlacements, setCreditsPlacements] = useState(
    Array.isArray(systemSettings?.creditsPlacements) && systemSettings.creditsPlacements.length > 0
      ? systemSettings.creditsPlacements
      : ['ALL']
  );

  useEffect(() => {
    setAiEnabled(Boolean(systemSettings?.aiEnabled ?? true));
    setZeroCostLock(Boolean(systemSettings?.zeroCostLockActive ?? false));
    setAiCap(String(systemSettings?.dailyAiLimitPerUser || 20));
    setWriteCap(String(systemSettings?.dailyWriteLimitPerUser || 100));
    setTutorialVideoTitle(systemSettings?.tutorialVideoTitle || '');
    setTutorialVideoUrl(systemSettings?.tutorialVideoUrl || '');
    setScheduleImportUrl(systemSettings?.scheduleImportUrl || '');
    setPomodoroFocusMinutes(String(systemSettings?.pomodoroFocusMinutes || 25));
    setPomodoroBreakMinutes(String(systemSettings?.pomodoroBreakMinutes || 5));
    setShowAttendanceInProgress(systemSettings?.showAttendanceInProgress !== false);
    setProgressAttendanceWeight(String(systemSettings?.progressAttendanceWeight ?? 25));
    setJitsiDomain(systemSettings?.jitsiDomain || 'meet.jit.si');
    setJitsiFallbackDomain(systemSettings?.jitsiFallbackDomain ?? 'meet.ffmuc.net');
    setFooterDevelopedBy(systemSettings?.footerDevelopedBy || '');
    setFooterPoweredBy(systemSettings?.footerPoweredBy || '');
    setFooterDirectedBy(systemSettings?.footerDirectedBy || '');
    setCreditsTypewriterEnabled(systemSettings?.creditsTypewriterEnabled !== false);
    setCreditsPlacements(
      Array.isArray(systemSettings?.creditsPlacements) && systemSettings.creditsPlacements.length > 0
        ? systemSettings.creditsPlacements
        : ['ALL']
    );
  }, [systemSettings]);

  const toggleCreditPlacement = (key) => {
    if (key === 'ALL' || key === 'NONE') {
      setCreditsPlacements([key]);
      return;
    }
    setCreditsPlacements((prev) => {
      const cleaned = prev.filter((p) => p !== 'ALL' && p !== 'NONE');
      const next = cleaned.includes(key) ? cleaned.filter((p) => p !== key) : [...cleaned, key];
      return next.length > 0 ? next : ['NONE'];
    });
  };

  const writesUsed = Number(userProfile?.writesToday || 0);
  const writesCap = Math.max(1, Number(systemSettings?.dailyWriteLimitPerUser || 100));
  const writesPct = Math.min(100, Math.round((writesUsed / writesCap) * 100));

  const roleLabel =
    userRole === 'SUPER_ADMIN'
      ? strings.roleSuperAdmin
      : userRole === 'ADMIN'
        ? strings.roleAdmin
        : userRole === 'DOCTOR'
          ? strings.roleDoctor
          : strings.roleStudent;

  const isGovernanceAdmin = userRole === 'ADMIN' || userRole === 'SUPER_ADMIN';

  const filteredUsers = useMemo(() => {
    const q = userSearch.trim().toLowerCase();
    if (!q) return usersDirectory;
    return usersDirectory.filter(
      (u) =>
        String(u.displayName || '').toLowerCase().includes(q) ||
        String(u.studentCode || '').toLowerCase().includes(q)
    );
  }, [usersDirectory, userSearch]);

  const filteredRoster = useMemo(() => {
    const q = rosterSearch.trim().toLowerCase();
    if (!q) return studentRoster;
    return studentRoster.filter(
      (r) =>
        String(r.studentCode || '').toLowerCase().includes(q) ||
        String(r.studentName || '').toLowerCase().includes(q) ||
        String(r.sectionName || '').toLowerCase().includes(q)
    );
  }, [studentRoster, rosterSearch]);

  const handleImportRosterFile = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.xlsx,.xls,.csv';
    input.onchange = async () => {
      const f = input.files?.[0];
      if (!f) return;
      setImportingRoster(true);
      try {
        const rawRows = await readSpreadsheetFile(f);
        const parsed = parseRosterRows(rawRows);
        const count = await bulkImportRoster(db, auth, parsed, departments);
        onShowToast(`${strings.rosterManagementTitle}: ${count}`);
      } catch (err) {
        onShowToast(safeUserErrorMessage(err, 'Could not import student roster.'));
      } finally {
        setImportingRoster(false);
      }
    };
    input.click();
  };

  const handleToggleDesktopNotifs = async (checked) => {
    if (checked && typeof Notification !== 'undefined' && Notification.permission === 'default') {
      const perm = await Notification.requestPermission().catch(() => 'denied');
      onSetDesktopNotifications(perm === 'granted');
    } else {
      onSetDesktopNotifications(checked);
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {/* Profile & Session Card */}
      <div className="m3-card">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <div className="pill pill-primary" style={{ padding: '10px', borderRadius: '12px' }}>
              <Shield size={22} />
            </div>
            <div>
              <div style={{ fontWeight: 800, fontSize: '1.15rem' }}>
                {userProfile?.displayName || strings.appName}
              </div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>
                {auth.currentUser?.email || ''}
              </div>
            </div>
          </div>
          <span className="pill pill-secondary">{roleLabel}</span>
        </div>

        <div className="muted">
          {strings.dailyWritesLabel}: {writesUsed} / {writesCap}
        </div>
        <div className="m3-progress-track">
          <div className="m3-progress-fill" style={{ width: `${writesPct}%`, background: 'var(--primary)' }} />
        </div>

        <div className="m3-subsurface" style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' }}>
          <div className="row-gap">
            <GraduationCap size={18} style={{ color: 'var(--primary)' }} />
            <div>
              <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>{strings.academicPlacementTitle}</div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>
                {[userProfile?.departmentName, userProfile?.academicYear, userProfile?.sectionName]
                  .filter(Boolean)
                  .join(' • ') || strings.unassignedDept}
              </div>
            </div>
          </div>
          {!(
            userRole === 'STUDENT' &&
            userProfile?.placementCompleted &&
            userProfile?.academicYear &&
            userProfile?.sectionName
          ) ? (
            <button type="button" className="btn btn-tonal" onClick={onOpenPlacementModal}>
              {strings.editPlacementAction}
            </button>
          ) : (
            <span className="pill pill-secondary" title={strings.academicPlacementTitle}>
              <Lock size={14} />
            </span>
          )}
        </div>

        {userRole === 'DOCTOR' ? (
          <div className="m3-subsurface" style={{ gap: '4px' }}>
            <div style={{ fontWeight: 700, fontSize: '0.88rem', color: 'var(--primary)' }}>
              {strings.doctorScopeLabel}
            </div>
            <div className="muted" style={{ fontSize: '0.82rem' }}>
              {[
                ...(userProfile?.assignedYears || []),
                ...(userProfile?.assignedDepartmentIds || []).map(
                  (id) => departments.find((d) => d.id === id)?.name || id
                ),
                ...(userProfile?.assignedCourseIds || []).map(
                  (id) => courses.find((c) => c.id === id)?.title || id
                )
              ].join(' • ') || strings.unassignedDept}
            </div>
          </div>
        ) : null}

        {userRole !== 'STUDENT' ? (
          <button type="button" className="btn btn-outlined" onClick={onSignOut}>
            <LogOut size={17} />
            <span>{strings.signOutAction}</span>
          </button>
        ) : null}
      </div>

      {/* Appearance & Desktop Notifications */}
      <div className="m3-card">
        <div className="row-gap">
          <Palette size={20} style={{ color: 'var(--primary)' }} />
          <h3 style={{ margin: 0 }}>{strings.appearanceCardTitle}</h3>
        </div>

        <span className="field-label">{strings.languageLabel}</span>
        <div className="row-gap">
          <button
            type="button"
            className={`m3-chip ${language === 'ARABIC' ? 'selected' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => onSetLanguage('ARABIC')}
          >
            <Globe size={15} />
            <span>العربية</span>
          </button>
          <button
            type="button"
            className={`m3-chip ${language === 'ENGLISH' ? 'selected' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => onSetLanguage('ENGLISH')}
          >
            <Globe size={15} />
            <span>English</span>
          </button>
        </div>

        <span className="field-label">{strings.themeLabel}</span>
        <div className="row-gap">
          <button
            type="button"
            className={`m3-chip ${themeMode === 'SYSTEM' ? 'selected' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => onSetThemeMode('SYSTEM')}
          >
            <SunMoon size={15} />
            <span>{strings.themeSystem}</span>
          </button>
          <button
            type="button"
            className={`m3-chip ${themeMode === 'DARK' ? 'selected' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => onSetThemeMode('DARK')}
          >
            <Moon size={15} />
            <span>{strings.themeDark}</span>
          </button>
          <button
            type="button"
            className={`m3-chip ${themeMode === 'LIGHT' ? 'selected' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => onSetThemeMode('LIGHT')}
          >
            <Sun size={15} />
            <span>{strings.themeLight}</span>
          </button>
        </div>

        <label className="row-between" style={{ cursor: 'pointer', paddingTop: '4px' }}>
          <span className="row-gap">
            <BellRing size={18} style={{ color: 'var(--secondary)' }} />
            <span>{strings.notificationsEnabledLabel}</span>
          </span>
          <input
            type="checkbox"
            checked={desktopNotificationsEnabled}
            onChange={(e) => handleToggleDesktopNotifs(e.target.checked)}
            style={{ width: '18px', height: '18px' }}
          />
        </label>

        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <label className="row-gap" style={{ cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={soundEnabled}
              onChange={(e) => onSetSoundEnabled?.(e.target.checked)}
              style={{ width: '18px', height: '18px' }}
            />
            <Volume2 size={18} style={{ color: 'var(--primary)' }} />
            <span>{strings.soundAlertsLabel}</span>
          </label>
          <button type="button" className="btn btn-tonal" onClick={onTestSound}>
            {strings.testSoundAction}
          </button>
        </div>

        {onForceRefreshCache ? (
          <div className="row-between" style={{ flexWrap: 'wrap', paddingTop: '4px' }}>
            <span className="muted" style={{ fontSize: '0.84rem' }}>
              {strings.forceRefreshAction}
            </span>
            <button
              type="button"
              className="btn btn-outlined"
              disabled={isRefreshingCache}
              onClick={() => onForceRefreshCache()}
            >
              {isRefreshingCache ? <span className="spinner" /> : <RefreshCw size={15} />}
              <span>{strings.forceRefreshAction}</span>
            </button>
          </div>
        ) : null}
      </div>

      {/* Tiered Support & Escalation Messaging */}
      <div className="m3-card">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <Headset size={20} style={{ color: 'var(--primary)' }} />
            <h3 style={{ margin: 0 }}>{strings.supportSectionTitle}</h3>
          </div>
          {userRole !== 'SUPER_ADMIN' ? (
            <button type="button" className="btn btn-primary" onClick={() => setShowComposeSupport(true)}>
              <Send size={15} />
              <span>{userRole === 'ADMIN' ? strings.contactSuperAdminAction : strings.contactAdminAction}</span>
            </button>
          ) : null}
        </div>

        {supportMessages.length === 0 ? (
          <div className="muted">{strings.noSupportMessages}</div>
        ) : (
          <SupportInboxContent
            strings={strings}
            userRole={userRole}
            currentUserId={currentUserId}
            messages={supportMessages}
            onReply={(msg) => setReplyingTo(msg)}
            onDelete={(msg) =>
              deleteSupportMessage(db, auth, msg.id).catch((e) =>
                onShowToast(safeUserErrorMessage(e, 'Could not delete support message.'))
              )
            }
            onZoomImage={(url) => setZoomImageUrl(url)}
          />
        )}
      </div>

      {/* Accounts & Role Management (Admin + Super Admin ONLY) */}
      {isGovernanceAdmin ? (
        <div className="m3-card">
          <div className="row-between" style={{ flexWrap: 'wrap' }}>
            <div className="row-gap">
              <Users size={20} style={{ color: 'var(--primary)' }} />
              <h3 style={{ margin: 0 }}>{strings.accountsSectionTitle}</h3>
            </div>
            {userRole === 'SUPER_ADMIN' ? (
              <button type="button" className="btn btn-primary" onClick={() => setShowInviteModal(true)}>
                <UserPlus size={16} />
                <span>{strings.addAccountAction}</span>
              </button>
            ) : null}
          </div>
          <div className="muted">
            {userRole === 'SUPER_ADMIN' ? strings.accountsSectionSub : strings.roleSuperAdminOnlyNote}
          </div>

          {roleInvites.length > 0 ? (
            <>
              <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>
                {strings.pendingInvitesTitle} ({roleInvites.length})
              </div>
              {roleInvites.map((invite) => {
                const canRevoke = userRole === 'SUPER_ADMIN';
                return (
                  <div key={invite.email} className="m3-subsurface" style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
                    <div>
                      <div style={{ fontWeight: 700 }}>
                        {invite.displayNameHint} • {invite.assignedRole}
                      </div>
                      <div className="muted" style={{ fontSize: '0.82rem' }}>
                        {invite.email} • {invite.status === 'CLAIMED' ? strings.claimedStatus : strings.pendingStatus}
                      </div>
                    </div>
                    {canRevoke ? (
                      <button
                        type="button"
                        className="icon-btn"
                        style={{ color: 'var(--error)' }}
                        onClick={() =>
                          revokeInvite(db, auth, invite.email).catch((e) =>
                            onShowToast(safeUserErrorMessage(e, 'Could not revoke invite.'))
                          )
                        }
                        title={strings.revokeInvite}
                      >
                        <Trash2 size={16} />
                      </button>
                    ) : null}
                  </div>
                );
              })}
            </>
          ) : null}

          <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>
            {strings.registeredUsersTitle} ({usersDirectory.length})
          </div>

          {usersDirectory.length > 3 ? (
            <div style={{ position: 'relative' }}>
              <Search
                size={16}
                style={{ position: 'absolute', top: '50%', insetInlineStart: '12px', transform: 'translateY(-50%)', color: 'var(--text-secondary)' }}
              />
              <input
                className="m3-input"
                style={{ paddingInlineStart: '36px' }}
                placeholder={strings.searchUsersHint}
                value={userSearch}
                onChange={(e) => setUserSearch(e.target.value)}
              />
            </div>
          ) : null}

          {filteredUsers.map((u) => {
            const disabled = Boolean(u.accountDisabled);
            const banUntil = Number(u.banUntilMillis || 0);
            const isTimedBanned = banUntil > Date.now();
            const targetNormRole = normalizeUserRole(u.role);
            const canBanTarget =
              u.userId !== currentUserId &&
              targetNormRole !== 'SUPER_ADMIN' &&
              (userRole === 'SUPER_ADMIN' || targetNormRole === 'STUDENT');
            const canManageDoctorTarget =
              u.userId !== currentUserId &&
              userRole === 'SUPER_ADMIN' &&
              (targetNormRole === 'STUDENT' || targetNormRole === 'DOCTOR');

            const rLabel =
              targetNormRole === 'SUPER_ADMIN'
                ? strings.roleSuperAdmin
                : targetNormRole === 'ADMIN'
                  ? strings.roleAdmin
                  : targetNormRole === 'DOCTOR'
                    ? strings.roleDoctor
                    : strings.roleStudent;
            return (
              <div
                key={u.userId}
                className="m3-subsurface"
                style={
                  disabled || isTimedBanned
                    ? { background: 'color-mix(in srgb, var(--error-container) 28%, transparent)' }
                    : undefined
                }
              >
                <div className="row-between">
                  <div>
                    <div style={{ fontWeight: 700 }}>
                      {u.displayName} {u.studentCode ? <span className="pill pill-tertiary">#{u.studentCode}</span> : null}
                    </div>
                    <div style={{ color: 'var(--primary)', fontSize: '0.82rem', fontWeight: 600 }}>
                      {rLabel} • AI {u.aiCallsToday || 0} • Sync {u.writesToday || 0}
                    </div>
                    {(u.departmentName || u.academicYear || u.sectionName) ? (
                      <div className="muted" style={{ fontSize: '0.78rem' }}>
                        {[u.departmentName, u.academicYear, u.sectionName].filter(Boolean).join(' • ')}
                      </div>
                    ) : null}
                    {isTimedBanned ? (
                      <div style={{ color: 'var(--error)', fontSize: '0.78rem', fontWeight: 600 }}>
                        {strings.bannedUntilLabel}: {new Date(banUntil).toLocaleString()}
                        {u.banReason ? ` (${u.banReason})` : ''}
                      </div>
                    ) : null}
                  </div>
                  <span className={`pill ${disabled || isTimedBanned ? 'pill-error' : 'pill-secondary'}`}>
                    {disabled || isTimedBanned ? strings.accountStatusDisabled : strings.accountStatusActive}
                  </span>
                </div>

                {(canBanTarget || canManageDoctorTarget || (userRole === 'SUPER_ADMIN' && u.userId !== currentUserId)) ? (
                  <div className="chip-row">
                    {canBanTarget ? (
                      <button
                        type="button"
                        className="btn btn-outlined"
                        onClick={() => setBanTargetUser(u)}
                      >
                        <Clock size={15} />
                        <span>{isTimedBanned ? strings.unbanUserAction : strings.banUserAction}</span>
                      </button>
                    ) : null}

                    {canManageDoctorTarget && targetNormRole === 'STUDENT' ? (
                      <button
                        type="button"
                        className="btn btn-tonal"
                        onClick={() => setDoctorScopeTarget({ user: u, mode: 'PROMOTE' })}
                      >
                        {strings.promoteToDoctor}
                      </button>
                    ) : null}

                    {canManageDoctorTarget && targetNormRole === 'DOCTOR' ? (
                      <>
                        <button
                          type="button"
                          className="btn btn-tonal"
                          onClick={() => setDoctorScopeTarget({ user: u, mode: 'EDIT' })}
                        >
                          {strings.editDoctorScopeAction}
                        </button>
                        <button
                          type="button"
                          className="btn btn-outlined"
                          onClick={() =>
                            demoteDoctorToStudent(db, auth, u.userId).catch((e) =>
                              onShowToast(safeUserErrorMessage(e, 'Could not update role.'))
                            )
                          }
                        >
                          {strings.demoteToStudent}
                        </button>
                      </>
                    ) : null}

                    {userRole === 'SUPER_ADMIN' && u.userId !== currentUserId ? (
                      <>
                        {targetNormRole === 'STUDENT' ? (
                          <>
                            <button
                              type="button"
                              className="btn btn-tonal"
                              onClick={() => setPlacementEditTarget(u)}
                            >
                              <Edit3 size={14} />
                              <span>{strings.editStudentPlacementAction}</span>
                            </button>
                            <button
                              type="button"
                              className="btn btn-outlined"
                              onClick={() =>
                                promoteUserToAdmin(db, auth, u).catch((e) =>
                                  onShowToast(safeUserErrorMessage(e, 'Could not update role.'))
                                )
                              }
                            >
                              {strings.promoteToAdmin}
                            </button>
                          </>
                        ) : null}

                        {targetNormRole !== 'SUPER_ADMIN' ? (
                          <button
                            type="button"
                            className="btn btn-tonal"
                            onClick={() =>
                              promoteUserToSuperAdmin(db, auth, u).catch((e) =>
                                onShowToast(safeUserErrorMessage(e, 'Could not update role.'))
                              )
                            }
                          >
                            {strings.promoteToSuperAdmin}
                          </button>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-outlined"
                            onClick={() =>
                              demoteSuperAdminToAdmin(db, auth, u.userId).catch((e) =>
                                onShowToast(safeUserErrorMessage(e, 'Could not update role.'))
                              )
                            }
                          >
                            {strings.demoteToAdmin}
                          </button>
                        )}

                        {targetNormRole === 'ADMIN' ? (
                          <button
                            type="button"
                            className="btn btn-outlined"
                            onClick={() =>
                              demoteAdminToStudent(db, auth, u.userId).catch((e) =>
                                onShowToast(safeUserErrorMessage(e, 'Could not update role.'))
                              )
                            }
                          >
                            {strings.demoteToStudent}
                          </button>
                        ) : null}

                        {targetNormRole !== 'SUPER_ADMIN' ? (
                          <button
                            type="button"
                            className={`btn ${disabled ? 'btn-outlined' : 'btn-danger-outlined'}`}
                            onClick={() =>
                              setUserAccountDisabled(db, auth, u, !disabled).catch((e) =>
                                onShowToast(safeUserErrorMessage(e, 'Could not update account status.'))
                              )
                            }
                          >
                            {disabled ? <CheckCircle2 size={15} /> : <Ban size={15} />}
                            <span>{disabled ? strings.enableAccountAction : strings.disableAccountAction}</span>
                          </button>
                        ) : null}

                        <button
                          type="button"
                          className="btn btn-danger-outlined"
                          onClick={() => setDeleteTargetUser(u)}
                        >
                          <Trash2 size={15} />
                          <span>{strings.deleteAccountAction}</span>
                        </button>
                      </>
                    ) : null}
                  </div>
                ) : null}
              </div>
            );
          })}
        </div>
      ) : null}

      {/* Student Code & Name Roster Management (SUPER_ADMIN ONLY) */}
      {userRole === 'SUPER_ADMIN' ? (
        <div className="m3-card">
          <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
            <div className="row-gap">
              <FileSpreadsheet size={20} style={{ color: 'var(--gold)' }} />
              <h3 style={{ margin: 0 }}>{strings.rosterManagementTitle} ({studentRoster.length})</h3>
            </div>
            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              <button type="button" className="btn btn-outlined" onClick={() => downloadRosterTemplateXlsx().catch(() => {})}>
                <Download size={15} />
                <span>{strings.downloadRosterTemplateAction}</span>
              </button>
              <button type="button" className="btn btn-tonal" disabled={importingRoster} onClick={handleImportRosterFile}>
                <Upload size={15} />
                <span>{strings.importRosterAction}</span>
              </button>
              <button type="button" className="btn btn-primary" onClick={() => setRosterModalEntry({})}>
                <UserPlus size={15} />
                <span>{strings.addRosterEntryAction}</span>
              </button>
            </div>
          </div>

          {studentRoster.length > 3 ? (
            <div style={{ position: 'relative' }}>
              <Search
                size={16}
                style={{ position: 'absolute', top: '50%', insetInlineStart: '12px', transform: 'translateY(-50%)', color: 'var(--text-secondary)' }}
              />
              <input
                className="m3-input"
                style={{ paddingInlineStart: '36px' }}
                placeholder={strings.searchStudentsHint}
                value={rosterSearch}
                onChange={(e) => setRosterSearch(e.target.value)}
              />
            </div>
          ) : null}

          <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', maxHeight: '320px', overflowY: 'auto' }}>
            {filteredRoster.slice(0, 80).map((entry) => {
              const isClaimed = Boolean(entry.claimedByUid);
              return (
                <div
                  key={entry.studentCode || entry.id}
                  className="m3-subsurface"
                  style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}
                >
                  <div>
                    <div style={{ fontWeight: 700 }}>
                      {entry.studentName} <span className="pill pill-tertiary">#{entry.studentCode}</span>
                    </div>
                    <div className="muted" style={{ fontSize: '0.78rem' }}>
                      {[entry.departmentName, entry.academicYear, entry.sectionName].filter(Boolean).join(' • ') || strings.unassignedDept}
                    </div>
                  </div>
                  <div className="row-gap">
                    <span className={`pill ${isClaimed ? 'pill-primary' : 'pill-secondary'}`}>
                      {isClaimed ? strings.rosterClaimedByLabel : strings.rosterUnclaimedLabel}
                    </span>
                    {isClaimed ? (
                      <button
                        type="button"
                        className="icon-btn"
                        title={strings.unlinkRosterClaimAction}
                        onClick={() =>
                          unlinkRosterClaim(db, auth, entry.studentCode).catch((e) =>
                            onShowToast(safeUserErrorMessage(e, 'Could not unlink student code.'))
                          )
                        }
                      >
                        <Link2Off size={15} />
                      </button>
                    ) : null}
                    <button
                      type="button"
                      className="icon-btn"
                      title={strings.editCourseAction}
                      onClick={() => setRosterModalEntry(entry)}
                    >
                      <Edit3 size={15} />
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ color: 'var(--error)' }}
                      title={strings.deleteLabel}
                      onClick={() =>
                        deleteRosterEntry(db, entry.studentCode).catch((e) =>
                          onShowToast(safeUserErrorMessage(e, 'Could not delete roster entry.'))
                        )
                      }
                    >
                      <Trash2 size={15} />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      ) : null}

      {/* Managed Academic Sections (SUPER_ADMIN ONLY) */}
      {userRole === 'SUPER_ADMIN' ? (
        <div className="m3-card">
          <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
            <div className="row-gap">
              <Layers size={20} style={{ color: 'var(--gold)' }} />
              <div>
                <h3 style={{ margin: 0 }}>{strings.sectionsManagementTitle} ({academicSections.length})</h3>
                <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.sectionsManagementSub}</div>
              </div>
            </div>
            <button type="button" className="btn btn-primary" onClick={() => setSectionModalTarget({})}>
              <Plus size={15} />
              <span>{strings.addSectionAction}</span>
            </button>
          </div>

          {academicSections.length === 0 ? (
            <div className="muted">{strings.noSectionsDefinedYet}</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', maxHeight: '280px', overflowY: 'auto' }}>
              {academicSections.map((sec) => (
                <div
                  key={sec.id}
                  className="m3-subsurface"
                  style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}
                >
                  <div>
                    <div style={{ fontWeight: 700 }}>
                      {sec.name}{' '}
                      <span className="pill pill-tertiary" style={{ fontSize: '0.72rem' }}>
                        {sec.sectionKey}
                      </span>
                    </div>
                    <div className="muted" style={{ fontSize: '0.78rem' }}>
                      {[sec.departmentName, sec.academicYear, `${strings.sectionOrderLabel}: ${sec.orderIndex ?? 0}`]
                        .filter(Boolean)
                        .join(' • ')}
                    </div>
                  </div>
                  <div className="row-gap">
                    <button
                      type="button"
                      className="icon-btn"
                      title={strings.editCourseAction}
                      onClick={() => setSectionModalTarget(sec)}
                    >
                      <Edit3 size={15} />
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ color: 'var(--error)' }}
                      title={strings.deleteLabel}
                      onClick={() =>
                        deleteAcademicSection(db, auth, sec.id).catch((e) =>
                          onShowToast(safeUserErrorMessage(e, 'Could not delete academic section.'))
                        )
                      }
                    >
                      <Trash2 size={15} />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      ) : null}

      {/* Super Admin Diagnostics & 1,000-User Readiness (SUPER_ADMIN ONLY) */}
      {userRole === 'SUPER_ADMIN' && onOpenDiagnostics ? (
        <div className="m3-card" style={{ borderColor: 'color-mix(in srgb, var(--gold) 45%, transparent)' }}>
          <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
            <div className="row-gap">
              <Activity size={20} style={{ color: 'var(--gold)' }} />
              <div>
                <h3 style={{ margin: 0 }}>{strings.diagnosticsTitle}</h3>
                <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.diagnosticsSubtitle}</div>
              </div>
            </div>
            <button type="button" className="btn btn-primary" onClick={() => onOpenDiagnostics()}>
              <Activity size={15} />
              <span>{strings.openDiagnosticsAction}</span>
            </button>
          </div>
        </div>
      ) : null}

      {/* Super Admin Policy & Connection Controls */}
      {userRole === 'SUPER_ADMIN' ? (
        <div className="m3-card">
          <div className="row-between">
            <div className="row-gap">
              <Settings size={20} style={{ color: 'var(--tertiary)' }} />
              <h3 style={{ margin: 0 }}>{strings.governanceTitle}</h3>
            </div>
            <button
              type="button"
              className="btn btn-outlined"
              onClick={() => setShowConnectionModal(true)}
            >
              <Settings size={15} />
              <span>{strings.firebaseSetupTitle}</span>
            </button>
          </div>

          <label className="row-between" style={{ cursor: 'pointer' }}>
            <span>{strings.enableAiTutorSwitch}</span>
            <input
              type="checkbox"
              checked={aiEnabled}
              onChange={(e) => setAiEnabled(e.target.checked)}
              style={{ width: '18px', height: '18px' }}
            />
          </label>

          <label className="row-between" style={{ cursor: 'pointer' }}>
            <span>{strings.emergencyZeroCostLock}</span>
            <input
              type="checkbox"
              checked={zeroCostLock}
              onChange={(e) => setZeroCostLock(e.target.checked)}
              style={{ width: '18px', height: '18px' }}
            />
          </label>

          <div className="row-gap">
            <div className="field-group">
              <label className="field-label">{strings.aiCapPerDay}</label>
              <input
                className="m3-input"
                type="number"
                min={1}
                max={100}
                value={aiCap}
                onChange={(e) => setAiCap(e.target.value)}
              />
            </div>
            <div className="field-group">
              <label className="field-label">{strings.writesCapPerDay}</label>
              <input
                className="m3-input"
                type="number"
                min={10}
                max={500}
                value={writeCap}
                onChange={(e) => setWriteCap(e.target.value)}
              />
            </div>
          </div>

          <div className="row-gap" style={{ flexWrap: 'wrap' }}>
            <div className="field-group" style={{ flex: 1 }}>
              <label className="field-label">{strings.pomodoroFocusMinLabel}</label>
              <input
                className="m3-input"
                type="number"
                min={1}
                max={180}
                value={pomodoroFocusMinutes}
                onChange={(e) => setPomodoroFocusMinutes(e.target.value)}
              />
            </div>
            <div className="field-group" style={{ flex: 1 }}>
              <label className="field-label">{strings.pomodoroBreakMinLabel}</label>
              <input
                className="m3-input"
                type="number"
                min={1}
                max={60}
                value={pomodoroBreakMinutes}
                onChange={(e) => setPomodoroBreakMinutes(e.target.value)}
              />
            </div>
          </div>

          <div className="field-group">
            <label className="field-label">{strings.scheduleImportUrlLabel}</label>
            <input
              className="m3-input"
              placeholder="https://docs.google.com/spreadsheets/..."
              value={scheduleImportUrl}
              onChange={(e) => setScheduleImportUrl(e.target.value)}
            />
          </div>

          <label className="row-between" style={{ cursor: 'pointer' }}>
            <span>{strings.showAttendanceInProgressLabel}</span>
            <input
              type="checkbox"
              checked={showAttendanceInProgress}
              onChange={(e) => setShowAttendanceInProgress(e.target.checked)}
              style={{ width: '18px', height: '18px' }}
            />
          </label>

          <div className="field-group">
            <label className="field-label">{strings.progressAttendanceWeightLabel}</label>
            <input
              className="m3-input"
              type="number"
              min={0}
              max={60}
              value={progressAttendanceWeight}
              onChange={(e) => setProgressAttendanceWeight(e.target.value)}
            />
          </div>

          <div className="field-group">
            <label className="field-label">{strings.tutorialTitleLabel}</label>
            <input
              className="m3-input"
              value={tutorialVideoTitle}
              onChange={(e) => setTutorialVideoTitle(e.target.value)}
            />
          </div>
          <div className="field-group">
            <label className="field-label">{strings.tutorialSettingsLabel}</label>
            <input
              className="m3-input"
              placeholder="https://youtube.com/..."
              value={tutorialVideoUrl}
              onChange={(e) => setTutorialVideoUrl(e.target.value)}
            />
          </div>

          <div className="field-group">
            <label className="field-label">{strings.footerDevelopedByLabel}</label>
            <input
              className="m3-input"
              placeholder="Developed by ..."
              value={footerDevelopedBy}
              onChange={(e) => setFooterDevelopedBy(e.target.value)}
            />
          </div>

          <div className="row-gap" style={{ flexWrap: 'wrap' }}>
            <div className="field-group" style={{ flex: 1 }}>
              <label className="field-label">{strings.footerPoweredByLabel}</label>
              <input
                className="m3-input"
                placeholder="Powered by ..."
                value={footerPoweredBy}
                onChange={(e) => setFooterPoweredBy(e.target.value)}
              />
            </div>
            <div className="field-group" style={{ flex: 1 }}>
              <label className="field-label">{strings.footerDirectedByLabel}</label>
              <input
                className="m3-input"
                placeholder="Directed by ..."
                value={footerDirectedBy}
                onChange={(e) => setFooterDirectedBy(e.target.value)}
              />
            </div>
          </div>

          <label className="row-between" style={{ cursor: 'pointer' }}>
            <span>{strings.creditsTypewriterLabel}</span>
            <input
              type="checkbox"
              checked={creditsTypewriterEnabled}
              onChange={(e) => setCreditsTypewriterEnabled(e.target.checked)}
              style={{ width: '18px', height: '18px' }}
            />
          </label>

          <div className="field-group">
            <label className="field-label">{strings.creditsPlacementsLabel}</label>
            <div className="chip-row" style={{ flexWrap: 'wrap' }}>
              {[
                ['ALL', strings.placementAllLabel],
                ['LOGIN', strings.placementLoginLabel],
                ['HOME', strings.placementHomeLabel],
                ['COURSES', strings.placementCoursesLabel],
                ['CHALLENGES', strings.placementChallengesLabel],
                ['PROFILE', strings.placementProfileLabel],
                ['NONE', strings.placementNoneLabel]
              ].map(([pKey, pLabel]) => (
                <button
                  key={pKey}
                  type="button"
                  className={`m3-chip ${creditsPlacements.includes(pKey) ? 'selected' : ''}`}
                  onClick={() => toggleCreditPlacement(pKey)}
                >
                  {pLabel}
                </button>
              ))}
            </div>
          </div>

          <div className="row-gap" style={{ flexWrap: 'wrap' }}>
            <div className="field-group" style={{ flex: 1 }}>
              <label className="field-label">
                <span className="row-gap" style={{ gap: '6px' }}>
                  <Server size={14} style={{ color: 'var(--gold)' }} />
                  <span>{strings.jitsiPrimaryDomainLabel}</span>
                </span>
              </label>
              <input
                className="m3-input"
                placeholder="meet.jit.si"
                value={jitsiDomain}
                onChange={(e) => setJitsiDomain(e.target.value)}
              />
            </div>
            <div className="field-group" style={{ flex: 1 }}>
              <label className="field-label">{strings.jitsiFallbackDomainLabel}</label>
              <input
                className="m3-input"
                placeholder="meet.ffmuc.net"
                value={jitsiFallbackDomain}
                onChange={(e) => setJitsiFallbackDomain(e.target.value)}
              />
            </div>
          </div>

          <button
            type="button"
            className="btn btn-primary"
            onClick={async () => {
              try {
                await updateSystemSettingsAsSuperAdmin(db, auth, {
                  dailyAiLimit: aiCap,
                  dailyWriteLimit: writeCap,
                  aiEnabled,
                  zeroCostLockActive: zeroCostLock,
                  tutorialVideoTitle,
                  tutorialVideoUrl,
                  scheduleImportUrl,
                  pomodoroFocusMinutes,
                  pomodoroBreakMinutes,
                  showAttendanceInProgress,
                  progressAttendanceWeight,
                  jitsiDomain,
                  jitsiFallbackDomain,
                  footerDevelopedBy,
                  footerPoweredBy,
                  footerDirectedBy,
                  creditsTypewriterEnabled,
                  creditsPlacements
                });
                onShowToast(strings.savePolicyButton);
              } catch (err) {
                onShowToast(safeUserErrorMessage(err, 'Could not save system settings.'));
              }
            }}
          >
            {strings.savePolicyButton}
          </button>
        </div>
      ) : null}

      {/* Security Audit Logs: STRICTLY SUPER_ADMIN ONLY */}
      {userRole === 'SUPER_ADMIN' ? (
        <div className="m3-card">
          <div
            className="row-between"
            style={{ cursor: 'pointer' }}
            onClick={() => setShowAuditLogs(!showAuditLogs)}
          >
            <div className="row-gap">
              <ShieldAlert size={20} style={{ color: 'var(--primary)' }} />
              <div>
                <div style={{ fontWeight: 700 }}>{strings.auditLogsTitle}</div>
                <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.auditLogsSubtitle}</div>
              </div>
            </div>
            {showAuditLogs ? <ChevronUp size={20} /> : <ChevronDown size={20} />}
          </div>

          {showAuditLogs ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {auditLogs.map((log) => (
                <div key={log.id} className="m3-subsurface">
                  <div className="row-between">
                    <span style={{ color: 'var(--primary)', fontWeight: 700, fontSize: '0.82rem' }}>
                      {log.action}
                    </span>
                    <span
                      style={{
                        fontWeight: 700,
                        fontSize: '0.8rem',
                        color:
                          log.severity === 'CRITICAL' || log.severity === 'HIGH'
                            ? 'var(--error)'
                            : log.severity === 'WARN'
                              ? 'var(--tertiary)'
                              : 'var(--secondary)'
                      }}
                    >
                      {log.severity}
                    </span>
                  </div>
                  <div style={{ fontSize: '0.9rem' }}>{log.details}</div>
                  <div className="muted" style={{ fontSize: '0.78rem' }}>
                    {log.actorLabel} • {log.targetPath}
                  </div>
                </div>
              ))}
            </div>
          ) : null}
        </div>
      ) : null}

      {showInviteModal ? (
        <InviteModal
          strings={strings}
          isSuperAdmin={userRole === 'SUPER_ADMIN'}
          departments={departments}
          courses={courses}
          onClose={() => setShowInviteModal(false)}
          onSubmit={async (payload) => {
            try {
              await inviteAccountByEmail(db, auth, payload);
              setShowInviteModal(false);
              onShowToast(strings.addAccountAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not create invite.'));
            }
          }}
        />
      ) : null}

      {doctorScopeTarget ? (
        <DoctorScopeModal
          strings={strings}
          target={doctorScopeTarget}
          departments={departments}
          courses={courses}
          onClose={() => setDoctorScopeTarget(null)}
          onConfirm={async (scope) => {
            try {
              if (doctorScopeTarget.mode === 'PROMOTE') {
                await promoteUserToDoctor(db, auth, doctorScopeTarget.user, scope);
              } else {
                await updateDoctorScope(db, auth, doctorScopeTarget.user, scope);
              }
              setDoctorScopeTarget(null);
              onShowToast(strings.savePolicyButton);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not update teaching scope.'));
            }
          }}
        />
      ) : null}

      {banTargetUser ? (
        <TimedBanModal
          strings={strings}
          language={language}
          user={banTargetUser}
          onClose={() => setBanTargetUser(null)}
          onConfirm={async (minutes, reason) => {
            try {
              await setUserTimedBan(db, auth, banTargetUser, minutes, reason);
              setBanTargetUser(null);
              onShowToast(minutes > 0 ? strings.banUserAction : strings.unbanUserAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not update restriction.'));
            }
          }}
        />
      ) : null}

      {deleteTargetUser ? (
        <div className="modal-backdrop" onClick={() => setDeleteTargetUser(null)}>
          <div className="modal-panel" style={{ maxWidth: '440px' }} onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: 0, color: 'var(--error)' }}>{strings.deleteAccountConfirmTitle}</h3>
            <div style={{ fontWeight: 700 }}>{deleteTargetUser.displayName}</div>
            <div className="muted" style={{ lineHeight: 1.5 }}>{strings.deleteAccountConfirmBody}</div>
            <div className="row-between" style={{ justifyContent: 'flex-end' }}>
              <button type="button" className="btn btn-text" onClick={() => setDeleteTargetUser(null)}>
                {strings.cancelAction}
              </button>
              <button
                type="button"
                className="btn"
                style={{ background: '#DC2626', color: '#FFFFFF' }}
                onClick={async () => {
                  try {
                    await deleteUserAccountAsSuperAdmin(db, auth, deleteTargetUser);
                    setDeleteTargetUser(null);
                    onShowToast(strings.accountDeletedToast);
                  } catch (err) {
                    onShowToast(safeUserErrorMessage(err, 'Could not delete user account.'));
                  }
                }}
              >
                {strings.deleteAccountAction}
              </button>
            </div>
          </div>
        </div>
      ) : null}

      {showComposeSupport ? (
        <ComposeSupportModal
          strings={strings}
          title={userRole === 'ADMIN' ? strings.contactSuperAdminAction : strings.contactAdminAction}
          onClose={() => setShowComposeSupport(false)}
          onSubmit={async ({ subject, body, imageFile }) => {
            try {
              await sendSupportMessage(db, auth, { userRole, subject, body, imageFile });
              setShowComposeSupport(false);
              onShowToast(strings.sendAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not send support message.'));
            }
          }}
        />
      ) : null}

      {replyingTo ? (
        <ReplySupportModal
          strings={strings}
          message={replyingTo}
          onClose={() => setReplyingTo(null)}
          onSubmit={async ({ replyText, imageFile }) => {
            try {
              await replyToSupportMessage(db, auth, { message: replyingTo, replyText, imageFile });
              setReplyingTo(null);
              onShowToast(strings.sendAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not send reply.'));
            }
          }}
        />
      ) : null}

      {showConnectionModal && userRole === 'SUPER_ADMIN' ? (
        <SuperAdminConnectionModal
          strings={strings}
          language={language}
          onClose={() => setShowConnectionModal(false)}
          onShowToast={onShowToast}
          onSaved={async (nextClients) => {
            onClientsUpdated?.(nextClients);
            setShowConnectionModal(false);
            onShowToast(language === 'ARABIC' ? 'تم حفظ إعدادات الربط' : 'Connection settings saved');
          }}
        />
      ) : null}

      {placementEditTarget ? (
        <EditStudentPlacementModal
          strings={strings}
          user={placementEditTarget}
          departments={departments}
          academicSections={academicSections}
          onClose={() => setPlacementEditTarget(null)}
          onSubmit={async (payload) => {
            try {
              await updateStudentPlacementAsSuperAdmin(db, auth, placementEditTarget, payload);
              setPlacementEditTarget(null);
              onShowToast(strings.savePolicyButton);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not update student placement.'));
            }
          }}
        />
      ) : null}

      {rosterModalEntry ? (
        <UpsertRosterModal
          strings={strings}
          entry={rosterModalEntry}
          departments={departments}
          academicSections={academicSections}
          onClose={() => setRosterModalEntry(null)}
          onSubmit={async (payload) => {
            try {
              await upsertRosterEntry(db, auth, payload);
              setRosterModalEntry(null);
              onShowToast(strings.savePolicyButton);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not save student roster record.'));
            }
          }}
        />
      ) : null}

      {sectionModalTarget ? (
        <UpsertAcademicSectionModal
          strings={strings}
          section={sectionModalTarget}
          departments={departments}
          onClose={() => setSectionModalTarget(null)}
          onSubmit={async (payload) => {
            try {
              await upsertAcademicSection(db, auth, payload);
              setSectionModalTarget(null);
              onShowToast(strings.saveSectionAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not save academic section.'));
            }
          }}
        />
      ) : null}

      {zoomImageUrl ? (
        <div className="modal-backdrop" onClick={() => setZoomImageUrl(null)}>
          <div className="modal-panel" style={{ maxWidth: '820px' }} onClick={(e) => e.stopPropagation()}>
            <div className="row-between">
              <span style={{ fontWeight: 700 }}>{strings.supportSectionTitle}</span>
              <button type="button" className="icon-btn" onClick={() => setZoomImageUrl(null)}>
                <X size={18} />
              </button>
            </div>
            <img
              src={zoomImageUrl}
              alt="Support attachment"
              style={{ width: '100%', maxHeight: '72vh', objectFit: 'contain', borderRadius: '10px' }}
            />
          </div>
        </div>
      ) : null}
    </div>
  );
}

function SupportInboxContent({ strings, userRole, currentUserId, messages, onReply, onDelete, onZoomImage }) {
  const canDelete = userRole === 'SUPER_ADMIN';
  if (userRole === 'STUDENT' || userRole === 'DOCTOR') {
    return (
      <>
        <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>{strings.mySentMessagesTitle}</div>
        {messages.map((m) => (
          <SupportTicketItem key={m.id} strings={strings} msg={m} canReply={false} canDelete={false} onReply={() => {}} onDelete={() => {}} onZoomImage={onZoomImage} />
        ))}
      </>
    );
  }

  if (userRole === 'ADMIN') {
    const adminToSuper = messages.filter((m) => m.channel === 'ADMIN_TO_SUPER' && m.senderUid === currentUserId);
    const studentInquiries = messages.filter((m) => m.channel === 'STUDENT_TO_ADMIN');
    return (
      <>
        {adminToSuper.length > 0 ? (
          <>
            <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>{strings.adminToSuperInboxTitle}</div>
            {adminToSuper.map((m) => (
              <SupportTicketItem key={m.id} strings={strings} msg={m} canReply={false} canDelete={false} onReply={() => {}} onDelete={() => {}} onZoomImage={onZoomImage} />
            ))}
          </>
        ) : null}
        {studentInquiries.length > 0 ? (
          <>
            <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>{strings.studentInquiriesTitle}</div>
            {studentInquiries.map((m) => (
              <SupportTicketItem key={m.id} strings={strings} msg={m} canReply canDelete={false} onReply={() => onReply(m)} onDelete={() => {}} onZoomImage={onZoomImage} />
            ))}
          </>
        ) : null}
      </>
    );
  }

  const escalations = messages.filter((m) => m.channel === 'ADMIN_TO_SUPER');
  const studentMsgs = messages.filter((m) => m.channel === 'STUDENT_TO_ADMIN');
  return (
    <>
      {escalations.length > 0 ? (
        <>
          <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>{strings.adminToSuperInboxTitle}</div>
          {escalations.map((m) => (
            <SupportTicketItem key={m.id} strings={strings} msg={m} canReply canDelete={canDelete} onReply={() => onReply(m)} onDelete={() => onDelete(m)} onZoomImage={onZoomImage} />
          ))}
        </>
      ) : null}
      {studentMsgs.length > 0 ? (
        <>
          <div style={{ fontWeight: 700, fontSize: '0.95rem' }}>{strings.studentInquiriesTitle}</div>
          {studentMsgs.map((m) => (
            <SupportTicketItem key={m.id} strings={strings} msg={m} canReply canDelete={canDelete} onReply={() => onReply(m)} onDelete={() => onDelete(m)} onZoomImage={onZoomImage} />
          ))}
        </>
      ) : null}
    </>
  );
}

function SupportTicketItem({ strings, msg, canReply, canDelete, onReply, onDelete, onZoomImage }) {
  const isReplied = msg.status === 'REPLIED' && Boolean(msg.replyText);
  const msgImgUrl = msg.attachmentBase64
    ? `data:${msg.attachmentMimeType || 'image/jpeg'};base64,${msg.attachmentBase64}`
    : null;
  const replyImgUrl = msg.replyAttachmentBase64
    ? `data:${msg.replyAttachmentMimeType || 'image/jpeg'};base64,${msg.replyAttachmentBase64}`
    : null;

  return (
    <div className="m3-subsurface">
      <div className="row-between">
        <span style={{ fontWeight: 700 }}>{msg.subject}</span>
        <span className={`pill ${isReplied ? 'pill-secondary' : 'pill-tertiary'}`}>
          {isReplied ? strings.statusReplied : strings.statusOpen}
        </span>
      </div>
      <div style={{ fontSize: '0.8rem', color: 'var(--primary)', fontWeight: 600 }}>
        {msg.senderName} ({msg.senderRole})
      </div>
      <div style={{ fontSize: '0.92rem' }}>{msg.body}</div>
      {msgImgUrl ? (
        <img
          src={msgImgUrl}
          alt={msg.attachmentName || 'Attachment'}
          onClick={() => onZoomImage(msgImgUrl)}
          style={{
            maxWidth: '240px',
            maxHeight: '160px',
            borderRadius: '10px',
            objectFit: 'cover',
            cursor: 'pointer'
          }}
        />
      ) : null}
      {isReplied ? (
        <div
          style={{
            background: 'color-mix(in srgb, var(--primary-container) 45%, transparent)',
            borderRadius: '10px',
            padding: '10px',
            display: 'flex',
            flexDirection: 'column',
            gap: '6px'
          }}
        >
          <div style={{ fontWeight: 700, color: 'var(--primary)', fontSize: '0.8rem' }}>
            {msg.repliedByName || strings.roleAdmin}
          </div>
          <div style={{ fontSize: '0.88rem' }}>{msg.replyText}</div>
          {replyImgUrl ? (
            <img
              src={replyImgUrl}
              alt={msg.replyAttachmentName || 'Reply attachment'}
              onClick={() => onZoomImage(replyImgUrl)}
              style={{
                maxWidth: '220px',
                maxHeight: '150px',
                borderRadius: '10px',
                objectFit: 'cover',
                cursor: 'pointer'
              }}
            />
          ) : null}
        </div>
      ) : null}
      {(canReply || canDelete) ? (
        <div className="row-gap">
          {canReply ? (
            <button type="button" className="btn btn-outlined" onClick={onReply}>
              <Reply size={15} />
              <span>{strings.replyAction}</span>
            </button>
          ) : null}
          {canDelete ? (
            <button
              type="button"
              className="icon-btn"
              style={{ color: 'var(--error)' }}
              onClick={onDelete}
              title={strings.deleteLabel}
            >
              <Trash2 size={16} />
            </button>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}

function TimedBanModal({ strings, language, user, onClose, onConfirm }) {
  const presets =
    language === 'ENGLISH'
      ? [
          { mins: 60, label: '1 Hour' },
          { mins: 360, label: '6 Hours' },
          { mins: 1440, label: '24 Hours' },
          { mins: 4320, label: '3 Days' },
          { mins: 10080, label: '7 Days' },
          { mins: 43200, label: '30 Days' },
          { mins: 0, label: 'Unban Now' }
        ]
      : [
          { mins: 60, label: 'ساعة واحدة' },
          { mins: 360, label: '6 ساعات' },
          { mins: 1440, label: '24 ساعة' },
          { mins: 4320, label: '3 أيام' },
          { mins: 10080, label: '7 أيام' },
          { mins: 43200, label: '30 يوماً' },
          { mins: 0, label: 'فك الحظر الآن' }
        ];
  const [durationMins, setDurationMins] = useState(
    Number(user.banUntilMillis || 0) > Date.now() ? 0 : 1440
  );
  const [reason, setReason] = useState(user.banReason || '');

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={(e) => {
          e.preventDefault();
          onConfirm(durationMins, reason);
        }}
      >
        <h3 style={{ margin: 0 }}>
          {strings.banModalTitle}: {user.displayName}
        </h3>
        <span className="field-label">{strings.banDurationLabel}</span>
        <div className="chip-row" style={{ flexWrap: 'wrap' }}>
          {presets.map((p) => (
            <button
              key={p.mins}
              type="button"
              className={`m3-chip ${durationMins === p.mins ? 'selected' : ''}`}
              onClick={() => setDurationMins(p.mins)}
            >
              {p.label}
            </button>
          ))}
        </div>
        {durationMins > 0 ? (
          <div className="field-group">
            <label className="field-label">{strings.banReasonLabel}</label>
            <input
              className="m3-input"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder={language === 'ENGLISH' ? 'Optional ban reason...' : 'اكتب سبب الحظر (اختياري)...'}
            />
          </div>
        ) : null}
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary">
            {durationMins > 0 ? strings.banUserAction : strings.unbanUserAction}
          </button>
        </div>
      </form>
    </div>
  );
}

function SuperAdminConnectionModal({ strings, language, onClose, onSaved, onShowToast }) {
  const initialCfg = getFirebaseRuntimeConfig();
  const [apiKeyInput, setApiKeyInput] = useState(initialCfg.apiKey);
  const [appIdInput, setAppIdInput] = useState(initialCfg.appId);
  const [projectIdInput, setProjectIdInput] = useState(initialCfg.projectId);
  const [dbIdInput, setDbIdInput] = useState(initialCfg.firestoreDatabaseId);
  const [appCheckTokenInput, setAppCheckTokenInput] = useState(initialCfg.appCheckDebugToken || '');
  const [webRecaptchaInput, setWebRecaptchaInput] = useState(initialCfg.webRecaptchaKey || '');

  const handleSave = async (e) => {
    e.preventDefault();
    try {
      saveFirebaseOverrideConfig({
        apiKey: apiKeyInput.trim(),
        appId: appIdInput.trim(),
        projectId: projectIdInput.trim() || 'gen-lang-client-0870704520',
        firestoreDatabaseId:
          dbIdInput.trim() || 'ai-studio-android-unicore-9b169dd7-0f78-40f7-9411-0587832d12de',
        ...((typeof __UNICORE_IS_PROD__ !== 'undefined' && __UNICORE_IS_PROD__) ? {} : { appCheckDebugToken: appCheckTokenInput.trim() }),
        webRecaptchaKey: webRecaptchaInput.trim()
      });
      const nextClients = await reinitializeFirebaseClients();
      await onSaved(nextClients);
    } catch (err) {
      onShowToast?.(safeUserErrorMessage(err, 'Failed to apply Firebase settings'));
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form className="modal-panel" onClick={(e) => e.stopPropagation()} onSubmit={handleSave}>
        <h3 style={{ margin: 0 }}>{strings.firebaseSetupTitle}</h3>
        <div className="field-group">
          <label className="field-label">Firebase Web API Key</label>
          <input className="m3-input" value={apiKeyInput} onChange={(e) => setApiKeyInput(e.target.value)} required />
        </div>
        <div className="field-group">
          <label className="field-label">Firebase Web App ID (AI Tutor)</label>
          <input className="m3-input" value={appIdInput} onChange={(e) => setAppIdInput(e.target.value)} />
        </div>
        <div className="field-group">
          <label className="field-label">Project ID</label>
          <input className="m3-input" value={projectIdInput} onChange={(e) => setProjectIdInput(e.target.value)} />
        </div>
        <div className="field-group">
          <label className="field-label">Firestore Database ID</label>
          <input className="m3-input" value={dbIdInput} onChange={(e) => setDbIdInput(e.target.value)} />
        </div>
        {!(typeof __UNICORE_IS_PROD__ !== 'undefined' && __UNICORE_IS_PROD__) ? (
          <div className="field-group">
            <label className="field-label">App Check Debug Token ({language === 'ARABIC' ? 'اختياري' : 'Optional'})</label>
            <input className="m3-input" value={appCheckTokenInput} onChange={(e) => setAppCheckTokenInput(e.target.value)} />
          </div>
        ) : null}
        <div className="field-group">
          <label className="field-label">Web reCAPTCHA v3 Site Key ({language === 'ARABIC' ? 'اختياري' : 'Optional'})</label>
          <input className="m3-input" value={webRecaptchaInput} onChange={(e) => setWebRecaptchaInput(e.target.value)} />
        </div>
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary">
            {strings.savePolicyButton}
          </button>
        </div>
      </form>
    </div>
  );
}

function ScopeSelector({ strings, departments = [], courses = [], deptIds, setDeptIds, years, setYears, courseIds, setCourseIds }) {
  const allYears = useMemo(() => {
    const s = new Set(['الفرقة الأولى', 'الفرقة الثانية', 'الفرقة الثالثة', 'الفرقة الرابعة']);
    departments.forEach((d) => (d.years || []).forEach((y) => s.add(y)));
    return Array.from(s);
  }, [departments]);

  const toggle = (list, setList, val) => {
    setList(list.includes(val) ? list.filter((x) => x !== val) : [...list, val]);
  };

  return (
    <div className="m3-subsurface" style={{ gap: '8px' }}>
      <span className="field-label">{strings.doctorScopeLabel}</span>

      {departments.length > 0 ? (
        <div className="chip-scroll">
          {departments.map((d) => (
            <button
              key={d.id}
              type="button"
              className={`m3-chip ${deptIds.includes(d.id) ? 'selected' : ''}`}
              onClick={() => toggle(deptIds, setDeptIds, d.id)}
            >
              {d.name}
            </button>
          ))}
        </div>
      ) : null}

      <div className="chip-scroll">
        {allYears.map((yr) => (
          <button
            key={yr}
            type="button"
            className={`m3-chip ${years.includes(yr) ? 'selected' : ''}`}
            onClick={() => toggle(years, setYears, yr)}
          >
            {yr}
          </button>
        ))}
      </div>

      {courses.length > 0 ? (
        <div className="chip-scroll">
          {courses.map((c) => (
            <button
              key={c.id}
              type="button"
              className={`m3-chip ${courseIds.includes(c.id) ? 'selected' : ''}`}
              onClick={() => toggle(courseIds, setCourseIds, c.id)}
            >
              {c.title}
            </button>
          ))}
        </div>
      ) : null}
    </div>
  );
}

function DoctorScopeModal({ strings, target, departments, courses, onClose, onConfirm }) {
  const [deptIds, setDeptIds] = useState(
    Array.isArray(target.user?.assignedDepartmentIds) ? target.user.assignedDepartmentIds : []
  );
  const [years, setYears] = useState(
    Array.isArray(target.user?.assignedYears) ? target.user.assignedYears : []
  );
  const [courseIds, setCourseIds] = useState(
    Array.isArray(target.user?.assignedCourseIds) ? target.user.assignedCourseIds : []
  );
  const hasAny = deptIds.length + years.length + courseIds.length > 0;

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        style={{ maxWidth: '580px' }}
        onClick={(e) => e.stopPropagation()}
        onSubmit={(e) => {
          e.preventDefault();
          if (!hasAny) return;
          onConfirm({
            assignedDepartmentIds: deptIds,
            assignedYears: years,
            assignedCourseIds: courseIds
          });
        }}
      >
        <h3 style={{ margin: 0 }}>
          {target.mode === 'PROMOTE' ? strings.promoteToDoctor : strings.editDoctorScopeAction}: {target.user?.displayName}
        </h3>
        <ScopeSelector
          strings={strings}
          departments={departments}
          courses={courses}
          deptIds={deptIds}
          setDeptIds={setDeptIds}
          years={years}
          setYears={setYears}
          courseIds={courseIds}
          setCourseIds={setCourseIds}
        />
        {!hasAny ? (
          <div style={{ color: 'var(--error)', fontSize: '0.82rem' }}>{strings.doctorScopeRequiredError}</div>
        ) : null}
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary" disabled={!hasAny}>
            {strings.savePolicyButton}
          </button>
        </div>
      </form>
    </div>
  );
}

function InviteModal({ strings, isSuperAdmin, departments = [], courses = [], onClose, onSubmit }) {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState('STUDENT');
  const [deptIds, setDeptIds] = useState([]);
  const [years, setYears] = useState([]);
  const [courseIds, setCourseIds] = useState([]);

  const doctorScopeValid = role !== 'DOCTOR' || deptIds.length + years.length + courseIds.length > 0;

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        style={{ maxWidth: '560px' }}
        onClick={(e) => e.stopPropagation()}
        onSubmit={(e) => {
          e.preventDefault();
          onSubmit({
            rawEmail: email,
            rawNameHint: name,
            assignedRole: role,
            assignedDepartmentIds: role === 'DOCTOR' ? deptIds : [],
            assignedYears: role === 'DOCTOR' ? years : [],
            assignedCourseIds: role === 'DOCTOR' ? courseIds : []
          });
        }}
      >
        <h3 style={{ margin: 0 }}>{strings.addAccountAction}</h3>
        <div className="field-group">
          <label className="field-label">{strings.inviteNameLabel}</label>
          <input className="m3-input" value={name} onChange={(e) => setName(e.target.value)} required />
        </div>
        <div className="field-group">
          <label className="field-label">{strings.inviteEmailLabel}</label>
          <input
            className="m3-input"
            type="email"
            placeholder="student@gmail.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>
        <span className="field-label">{strings.selectRoleLabel}</span>
        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button
            type="button"
            className={`m3-chip ${role === 'STUDENT' ? 'selected' : ''}`}
            onClick={() => setRole('STUDENT')}
          >
            {strings.roleStudent}
          </button>
          <button
            type="button"
            className={`m3-chip ${role === 'DOCTOR' ? 'selected' : ''}`}
            onClick={() => setRole('DOCTOR')}
          >
            {strings.roleDoctor}
          </button>
          {isSuperAdmin ? (
            <>
              <button
                type="button"
                className={`m3-chip ${role === 'ADMIN' ? 'selected' : ''}`}
                onClick={() => setRole('ADMIN')}
              >
                {strings.roleAdmin}
              </button>
              <button
                type="button"
                className={`m3-chip ${role === 'SUPER_ADMIN' ? 'selected' : ''}`}
                onClick={() => setRole('SUPER_ADMIN')}
              >
                {strings.roleSuperAdmin}
              </button>
            </>
          ) : null}
        </div>
        {role === 'DOCTOR' ? (
          <>
            <ScopeSelector
              strings={strings}
              departments={departments}
              courses={courses}
              deptIds={deptIds}
              setDeptIds={setDeptIds}
              years={years}
              setYears={setYears}
              courseIds={courseIds}
              setCourseIds={setCourseIds}
            />
            {!doctorScopeValid ? (
              <div style={{ color: 'var(--error)', fontSize: '0.8rem' }}>{strings.doctorScopeRequiredError}</div>
            ) : null}
          </>
        ) : null}
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary" disabled={!email.trim() || !name.trim() || !doctorScopeValid}>
            {strings.addAccountAction}
          </button>
        </div>
      </form>
    </div>
  );
}

function ComposeSupportModal({ strings, title, onClose, onSubmit }) {
  const [subject, setSubject] = useState('');
  const [body, setBody] = useState('');
  const [imageFile, setImageFile] = useState(null);
  const [sending, setSending] = useState(false);

  const pickImage = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/png,image/jpeg';
    input.onchange = () => {
      const f = input.files?.[0];
      if (f) setImageFile(f);
    };
    input.click();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSending(true);
          await onSubmit({ subject, body, imageFile });
          setSending(false);
        }}
      >
        <h3 style={{ margin: 0 }}>{title}</h3>
        <div className="field-group">
          <label className="field-label">{strings.supportSubjectLabel}</label>
          <input className="m3-input" value={subject} onChange={(e) => setSubject(e.target.value)} required />
        </div>
        <div className="field-group">
          <label className="field-label">{strings.supportBodyLabel}</label>
          <textarea className="m3-textarea" rows={4} value={body} onChange={(e) => setBody(e.target.value)} required />
        </div>
        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-outlined" onClick={pickImage}>
            <ImageIcon size={15} />
            <span>{strings.attachPhotoAction}</span>
          </button>
          {imageFile ? (
            <div className="row-gap pill pill-secondary" style={{ padding: '6px 10px' }}>
              <span>{imageFile.name}</span>
              <button
                type="button"
                className="icon-btn"
                style={{ width: '22px', height: '22px' }}
                onClick={() => setImageFile(null)}
              >
                <X size={13} />
              </button>
            </div>
          ) : null}
        </div>
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary" disabled={sending || !subject.trim() || !body.trim()}>
            {sending ? <span className="spinner" /> : strings.sendAction}
          </button>
        </div>
      </form>
    </div>
  );
}

function ReplySupportModal({ strings, message, onClose, onSubmit }) {
  const [reply, setReply] = useState(message.replyText || '');
  const [imageFile, setImageFile] = useState(null);
  const [sending, setSending] = useState(false);

  const pickImage = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/png,image/jpeg';
    input.onchange = () => {
      const f = input.files?.[0];
      if (f) setImageFile(f);
    };
    input.click();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSending(true);
          await onSubmit({ replyText: reply, imageFile });
          setSending(false);
        }}
      >
        <h3 style={{ margin: 0 }}>
          {strings.replyAction}: {message.subject}
        </h3>
        <div className="muted">{message.body}</div>
        <div className="field-group">
          <label className="field-label">{strings.replyHint}</label>
          <textarea className="m3-textarea" rows={4} value={reply} onChange={(e) => setReply(e.target.value)} required />
        </div>
        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-outlined" onClick={pickImage}>
            <ImageIcon size={15} />
            <span>{strings.attachPhotoAction}</span>
          </button>
          {imageFile ? (
            <div className="row-gap pill pill-secondary" style={{ padding: '6px 10px' }}>
              <span>{imageFile.name}</span>
              <button
                type="button"
                className="icon-btn"
                style={{ width: '22px', height: '22px' }}
                onClick={() => setImageFile(null)}
              >
                <X size={13} />
              </button>
            </div>
          ) : null}
        </div>
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary" disabled={sending || !reply.trim()}>
            {sending ? <span className="spinner" /> : strings.sendAction}
          </button>
        </div>
      </form>
    </div>
  );
}

function EditStudentPlacementModal({
  strings,
  user,
  departments = [],
  academicSections = [],
  onClose,
  onSubmit
}) {
  const [deptId, setDeptId] = useState(user?.departmentId || departments[0]?.id || '');
  const [deptNameInput, setDeptNameInput] = useState(user?.departmentName || departments[0]?.name || '');
  const [year, setYear] = useState(user?.academicYear || departments[0]?.years?.[0] || '');
  const [sectionName, setSectionName] = useState(user?.sectionName || '');
  const [studentCode, setStudentCode] = useState(user?.studentCode || '');
  const [saving, setSaving] = useState(false);

  const sectionChips = useMemo(() => {
    const names = Array.from(
      new Set((academicSections || []).map((s) => String(s?.name || '').trim()).filter(Boolean))
    );
    return names.length > 0 ? names : DEFAULT_SECTION_CHIPS;
  }, [academicSections]);

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        style={{ maxWidth: '480px' }}
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSaving(true);
          await onSubmit({
            departmentId: deptId || '',
            departmentName: deptNameInput,
            academicYear: year,
            sectionName,
            studentCode
          });
          setSaving(false);
        }}
      >
        <h3 style={{ margin: 0 }}>{strings.editStudentPlacementAction}: {user?.displayName}</h3>
        <div className="field-group">
          <label className="field-label">{strings.studentCodeLabel}</label>
          <input className="m3-input" value={studentCode} onChange={(e) => setStudentCode(e.target.value)} />
        </div>
        {departments.length > 0 ? (
          <div className="field-group">
            <label className="field-label">{strings.selectDepartmentLabel}</label>
            <select
              className="m3-input"
              value={deptId}
              onChange={(e) => {
                const chosen = departments.find((d) => d.id === e.target.value);
                setDeptId(e.target.value);
                if (chosen) {
                  setDeptNameInput(chosen.name);
                  if (chosen.years?.length && !chosen.years.includes(year)) {
                    setYear(chosen.years[0]);
                  }
                }
              }}
            >
              <option value="">{strings.unassignedDept}</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </div>
        ) : (
          <div className="field-group">
            <label className="field-label">{strings.departmentNameLabel}</label>
            <input className="m3-input" value={deptNameInput} onChange={(e) => setDeptNameInput(e.target.value)} required />
          </div>
        )}
        <div className="row-gap">
          <div className="field-group" style={{ flex: 1 }}>
            <label className="field-label">{strings.selectYearLabel}</label>
            <input className="m3-input" value={year} onChange={(e) => setYear(e.target.value)} required />
          </div>
          <div className="field-group" style={{ flex: 1 }}>
            <label className="field-label">{strings.sectionLabel}</label>
            <input className="m3-input" value={sectionName} onChange={(e) => setSectionName(e.target.value)} required />
          </div>
        </div>
        <div className="chip-scroll">
          {sectionChips.map((sec) => (
            <button
              key={sec}
              type="button"
              className={`m3-chip ${sectionName.trim() && sectionsMatch(sectionName, sec) ? 'selected' : ''}`}
              onClick={() => setSectionName(sec)}
            >
              {sec}
            </button>
          ))}
        </div>
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>{strings.cancelAction}</button>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? <span className="spinner" /> : strings.savePolicyButton}
          </button>
        </div>
      </form>
    </div>
  );
}

function UpsertRosterModal({
  strings,
  entry,
  departments = [],
  academicSections = [],
  onClose,
  onSubmit
}) {
  const isEdit = Boolean(entry?.studentCode);
  const [studentCode, setStudentCode] = useState(entry?.studentCode || '');
  const [studentName, setStudentName] = useState(entry?.studentName || '');
  const [deptId, setDeptId] = useState(entry?.departmentId || departments[0]?.id || '');
  const [deptName, setDeptName] = useState(entry?.departmentName || departments[0]?.name || '');
  const [academicYear, setAcademicYear] = useState(entry?.academicYear || departments[0]?.years?.[0] || '');
  const [sectionName, setSectionName] = useState(entry?.sectionName || '');
  const [saving, setSaving] = useState(false);

  const sectionChips = useMemo(() => {
    const names = Array.from(
      new Set((academicSections || []).map((s) => String(s?.name || '').trim()).filter(Boolean))
    );
    return names.length > 0 ? names : DEFAULT_SECTION_CHIPS;
  }, [academicSections]);

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        style={{ maxWidth: '480px' }}
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSaving(true);
          await onSubmit({
            studentCode,
            studentName,
            departmentId: deptId || null,
            departmentName: deptName || null,
            academicYear: academicYear || null,
            sectionName: sectionName || null
          });
          setSaving(false);
        }}
      >
        <h3 style={{ margin: 0 }}>{strings.addRosterEntryAction}</h3>
        <div className="field-group">
          <label className="field-label">{strings.studentCodeLabel}</label>
          <input className="m3-input" value={studentCode} onChange={(e) => setStudentCode(e.target.value)} disabled={isEdit} required />
        </div>
        <div className="field-group">
          <label className="field-label">{strings.fullNameConfirmLabel}</label>
          <input className="m3-input" value={studentName} onChange={(e) => setStudentName(e.target.value)} required />
        </div>
        {departments.length > 0 ? (
          <div className="field-group">
            <label className="field-label">{strings.selectDepartmentLabel}</label>
            <select
              className="m3-input"
              value={deptId}
              onChange={(e) => {
                const chosen = departments.find((d) => d.id === e.target.value);
                setDeptId(e.target.value);
                setDeptName(chosen?.name || '');
              }}
            >
              <option value="">{strings.unassignedDept}</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </div>
        ) : null}
        <div className="row-gap">
          <div className="field-group" style={{ flex: 1 }}>
            <label className="field-label">{strings.selectYearLabel}</label>
            <input className="m3-input" value={academicYear} onChange={(e) => setAcademicYear(e.target.value)} />
          </div>
          <div className="field-group" style={{ flex: 1 }}>
            <label className="field-label">{strings.sectionLabel}</label>
            <input className="m3-input" value={sectionName} onChange={(e) => setSectionName(e.target.value)} />
          </div>
        </div>
        <div className="chip-scroll">
          {sectionChips.map((sec) => (
            <button
              key={sec}
              type="button"
              className={`m3-chip ${sectionName.trim() && sectionsMatch(sectionName, sec) ? 'selected' : ''}`}
              onClick={() => setSectionName(sec)}
            >
              {sec}
            </button>
          ))}
        </div>
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>{strings.cancelAction}</button>
          <button type="submit" className="btn btn-primary" disabled={saving || !studentCode.trim() || !studentName.trim()}>
            {saving ? <span className="spinner" /> : strings.savePolicyButton}
          </button>
        </div>
      </form>
    </div>
  );
}

function UpsertAcademicSectionModal({ strings, section, departments = [], onClose, onSubmit }) {
  const [name, setName] = useState(section?.name || '');
  const [orderIndex, setOrderIndex] = useState(String(section?.orderIndex ?? 0));
  const [deptId, setDeptId] = useState(section?.departmentId || '');
  const [academicYear, setAcademicYear] = useState(section?.academicYear || '');
  const [saving, setSaving] = useState(false);

  const chosenDept = departments.find((d) => d.id === deptId) || null;

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        style={{ maxWidth: '460px' }}
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSaving(true);
          await onSubmit({
            existingSectionId: section?.id || null,
            name,
            orderIndex,
            departmentId: chosenDept?.id || null,
            departmentName: chosenDept?.name || null,
            academicYear: academicYear || null
          });
          setSaving(false);
        }}
      >
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{section?.id ? strings.saveSectionAction : strings.addSectionAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose}><X size={18} /></button>
        </div>
        <div className="row-gap">
          <div className="field-group" style={{ flex: 2 }}>
            <label className="field-label">{strings.sectionNameInputLabel}</label>
            <input className="m3-input" value={name} onChange={(e) => setName(e.target.value)} required />
          </div>
          <div className="field-group" style={{ flex: 1 }}>
            <label className="field-label">{strings.sectionOrderLabel}</label>
            <input
              className="m3-input"
              type="number"
              min={0}
              max={500}
              value={orderIndex}
              onChange={(e) => setOrderIndex(e.target.value)}
            />
          </div>
        </div>
        {departments.length > 0 ? (
          <div className="field-group">
            <label className="field-label">{strings.selectDepartmentLabel}</label>
            <select
              className="m3-input"
              value={deptId}
              onChange={(e) => setDeptId(e.target.value)}
            >
              <option value="">{strings.allDepartments}</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </div>
        ) : null}
        <div className="field-group">
          <label className="field-label">{strings.selectYearLabel}</label>
          <input
            className="m3-input"
            placeholder={strings.allYears}
            value={academicYear}
            onChange={(e) => setAcademicYear(e.target.value)}
          />
        </div>
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>{strings.cancelAction}</button>
          <button type="submit" className="btn btn-primary" disabled={saving || !name.trim()}>
            {saving ? <span className="spinner" /> : strings.saveSectionAction}
          </button>
        </div>
      </form>
    </div>
  );
}
