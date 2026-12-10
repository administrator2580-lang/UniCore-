import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  BookOpen,
  CalendarDays,
  CheckCircle2,
  ClipboardList,
  Clock,
  Coffee,
  Download,
  Info,
  Link2,
  Megaphone,
  Pause,
  Pin,
  Play,
  PlayCircle,
  Plus,
  QrCode,
  Radio,
  RefreshCw,
  RotateCcw,
  ScanLine,
  Sparkles,
  Square,
  Trash2,
  Trophy,
  Upload,
  Video,
  X
} from 'lucide-react';
import {
  bulkImportScheduleItems,
  canManageAcademicItem,
  createInstruction,
  createLecture,
  createScheduleItem,
  deleteInstruction,
  deleteLecture,
  deleteScheduleItem,
  matchesStudentScope,
  regenerateLectureRoom,
  toggleAssignmentCompleted,
  updateLectureStatus
} from '../data/firestoreService';
import {
  currentRoundId,
  defaultExplanation,
  findCurriculumQuestionById,
  formatCountdown,
  loadFunState,
  nextRefreshMillis,
  saveFunState,
  selectCurriculumRoundQuestions,
  shuffleQuestionOptions,
  targetQuestionCount
} from '../data/funTrivia';
import {
  downloadScheduleTemplateXlsx,
  fetchScheduleRowsFromUrl,
  parseScheduleRows,
  readSpreadsheetFile
} from '../utils/excelUtils';
import { openExternalHttpsUrl } from '../utils/externalLink';
import { safeUserErrorMessage } from '../security/validators';
import { formatAssignmentCountdown } from '../utils/countdown';
import { sectionsMatch } from '../utils/arabicNormalize';
import CohortTimetableSection from './CohortTimetableSection';
import StudentGuidePlayer from './StudentGuidePlayer';

const DAYS_LIST = [
  { id: 0, ar: 'السبت', en: 'Saturday' },
  { id: 1, ar: 'الأحد', en: 'Sunday' },
  { id: 2, ar: 'الاثنين', en: 'Monday' },
  { id: 3, ar: 'الثلاثاء', en: 'Tuesday' },
  { id: 4, ar: 'الأربعاء', en: 'Wednesday' },
  { id: 5, ar: 'الخميس', en: 'Thursday' },
  { id: 6, ar: 'الجمعة', en: 'Friday' }
];

const DEFAULT_SECTION_NAMES = ['سكشن 1', 'سكشن 2', 'سكشن 3', 'سكشن 4'];

function resolveSectionSuggestions(academicSections = [], deptId = '', year = '') {
  const scoped = (academicSections || []).filter((sec) => {
    const deptOk = !sec.departmentId || !deptId || sec.departmentId === deptId;
    const yearOk =
      !sec.academicYear ||
      !year.trim() ||
      sec.academicYear.trim().toLowerCase() === year.trim().toLowerCase();
    return deptOk && yearOk;
  });
  const pool = scoped.length > 0 ? scoped : academicSections || [];
  const names = Array.from(
    new Set(pool.map((s) => String(s?.name || '').trim()).filter(Boolean))
  );
  return names.length > 0 ? names : DEFAULT_SECTION_NAMES;
}

export default function CampusHubView({
  strings,
  language,
  db,
  auth,
  userRole,
  userProfile,
  systemSettings,
  departments,
  academicSections = [],
  courses = [],
  scheduleItems,
  assignments = [],
  lectures = [],
  lectureAttendances = [],
  attendanceSessions = [],
  instructions,
  pomodoroState,
  onStartPomodoro,
  onPausePomodoro,
  onResetPomodoro,
  onJoinLecture,
  onOpenQrScanner = null,
  onStartAttendanceQr = null,
  onOpenAttendanceSession = null,
  onDeleteAttendanceSession = null,
  timetableState = null,
  onRefreshTimetable = null,
  onPublishTimetable = null,
  onDeleteTimetable = null,
  onShowToast
}) {
  const canManage = userRole !== 'STUDENT';
  const isGovernanceAdmin = userRole === 'ADMIN' || userRole === 'SUPER_ADMIN';
  const currentUid = auth.currentUser?.uid || '';
  const isArabic = language !== 'ENGLISH';
  const completedIds = Array.isArray(userProfile?.completedAssignmentIds)
    ? userProfile.completedAssignmentIds
    : [];
  const [subTab, setSubTab] = useState('LECTURES'); // SCHEDULE | LECTURES | INSTRUCTIONS | GUIDE | FUN
  const [selectedDayFilter, setSelectedDayFilter] = useState(null);
  const [syncingSchedule, setSyncingSchedule] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [showAddSchedule, setShowAddSchedule] = useState(false);
  const [showImportSchedule, setShowImportSchedule] = useState(false);
  const [showAddLecture, setShowAddLecture] = useState(false);
  const [showAddInstruction, setShowAddInstruction] = useState(false);
  const [pendingDeleteSession, setPendingDeleteSession] = useState(null);
  const [deletingSession, setDeletingSession] = useState(false);

  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  const openExternal = (url) => openExternalHttpsUrl(url, onShowToast);

  const scopedSchedule = useMemo(
    () =>
      scheduleItems.filter(
        (s) =>
          matchesStudentScope(userProfile, userRole, s) &&
          (selectedDayFilter === null || Number(s.dayOfWeek) === selectedDayFilter)
      ),
    [scheduleItems, userProfile, userRole, selectedDayFilter]
  );

  const scopedAttendanceSessions = useMemo(
    () =>
      attendanceSessions.filter((sess) => {
        if (userRole === 'DOCTOR') {
          return (
            sess.hostUid === currentUid ||
            canManageAcademicItem(userProfile, userRole, {
              courseId: sess.courseId,
              departmentId: sess.departmentId,
              academicYear: sess.academicYear
            })
          );
        }
        return matchesStudentScope(userProfile, userRole, sess);
      }),
    [attendanceSessions, userProfile, userRole, currentUid]
  );

  const handleSyncScheduleUrl = async () => {
    const url = systemSettings?.scheduleImportUrl;
    if (!url) return;
    setSyncingSchedule(true);
    try {
      const rawRows = await fetchScheduleRowsFromUrl(url);
      const parsed = parseScheduleRows(rawRows);
      const count = await bulkImportScheduleItems(db, auth, parsed, departments, courses);
      onShowToast(`${strings.syncScheduleAction}: ${count}`);
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not sync schedule from link.'));
    } finally {
      setSyncingSchedule(false);
    }
  };

  const scopedAssignments = useMemo(
    () =>
      assignments
        .filter((a) => matchesStudentScope(userProfile, userRole, a))
        .map((a) => {
          const isDone = completedIds.includes(a.id);
          const dueMs = Number(a.dueAtMillis) || 0;
          const isOverdue = !isDone && dueMs > 0 && nowMs > dueMs;
          const isDueSoon = !isDone && dueMs >= nowMs && dueMs - nowMs <= 24 * 60 * 60 * 1000;
          return { ...a, isDone, isOverdue, isDueSoon };
        }),
    [assignments, userProfile, userRole, completedIds, nowMs]
  );

  const scopedLectures = useMemo(
    () =>
      lectures.filter((lec) =>
        matchesStudentScope(userProfile, userRole, {
          courseId: lec.courseId,
          departmentId: lec.departmentId,
          departmentName: lec.departmentName,
          academicYear: lec.academicYear || lec.year,
          sectionName: lec.sectionName || lec.section
        })
      ),
    [lectures, userProfile, userRole]
  );

  const scopedInstructions = useMemo(
    () => instructions.filter((i) => matchesStudentScope(userProfile, userRole, i)),
    [instructions, userProfile, userRole]
  );

  const scopedDepartmentsForDoctor = useMemo(() => {
    if (userRole !== 'DOCTOR') return departments;
    const docDepts = Array.isArray(userProfile?.assignedDepartmentIds) ? userProfile.assignedDepartmentIds : [];
    const docYears = Array.isArray(userProfile?.assignedYears) ? userProfile.assignedYears : [];
    return departments
      .filter((d) => docDepts.length === 0 || docDepts.includes(d.id))
      .map((d) => {
        if (docYears.length === 0) return d;
        const filteredYears = (d.years || []).filter((y) =>
          docYears.some((ay) => ay.trim().toLowerCase() === String(y).trim().toLowerCase())
        );
        return { ...d, years: filteredYears.length > 0 ? filteredYears : docYears };
      });
  }, [departments, userRole, userProfile]);

  const scopedCoursesForManage = useMemo(() => {
    if (userRole !== 'DOCTOR') return courses;
    return courses.filter((c) =>
      canManageAcademicItem(userProfile, userRole, {
        courseId: c.id,
        departmentId: c.departmentId,
        academicYear: c.academicYear
      })
    );
  }, [courses, userRole, userProfile]);

  const dayLabel = (dayNum) => {
    const found = DAYS_LIST.find((d) => d.id === Number(dayNum));
    if (!found) return '';
    return language === 'ENGLISH' ? found.en : found.ar;
  };

  const scheduleTypeLabel = (type) => {
    switch (type) {
      case 'SECTION':
        return strings.scheduleTypeSection;
      case 'ASSIGNMENT':
        return strings.scheduleTypeAssignment;
      case 'EXAM':
        return strings.scheduleTypeExam;
      default:
        return strings.scheduleTypeLecture;
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {/* Campus Navigation Chips */}
      <div className="chip-scroll">
        {[
          { id: 'LECTURES', label: strings.campusLecturesTab, icon: Radio },
          { id: 'SCHEDULE', label: strings.campusScheduleTab, icon: CalendarDays },
          { id: 'INSTRUCTIONS', label: strings.campusInstructionsTab, icon: Megaphone },
          { id: 'GUIDE', label: strings.campusGuideTab, icon: BookOpen },
          { id: 'FUN', label: strings.campusFunTab, icon: Coffee }
        ].map((item) => {
          const IconComp = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              className={`m3-chip ${subTab === item.id ? 'selected' : ''}`}
              onClick={() => setSubTab(item.id)}
            >
              <IconComp size={15} />
              <span>{item.label}</span>
            </button>
          );
        })}
      </div>

      {/* 1. EMBEDDED LIVE LECTURES (JITSI MEET ONLY) */}
      {subTab === 'LECTURES' ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
            <h3 style={{ margin: 0 }}>{strings.campusLecturesTab}</h3>
            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              {userRole === 'STUDENT' && onOpenQrScanner ? (
                <button type="button" className="btn btn-primary" onClick={onOpenQrScanner}>
                  <ScanLine size={16} />
                  <span>{strings.scanAttendanceQrAction}</span>
                </button>
              ) : null}
              {canManage && onStartAttendanceQr ? (
                <button
                  type="button"
                  className="btn btn-tonal"
                  onClick={() =>
                    onStartAttendanceQr({
                      courseId: scopedCoursesForManage[0]?.id || 'general_course',
                      courseName: scopedCoursesForManage[0]?.title || strings.campusLecturesTab,
                      departmentId: scopedCoursesForManage[0]?.departmentId || departments[0]?.id || null,
                      departmentName: scopedCoursesForManage[0]?.departmentName || departments[0]?.name || null,
                      academicYear: scopedCoursesForManage[0]?.academicYear || userProfile?.assignedYears?.[0] || 'ALL',
                      sectionName: scopedCoursesForManage[0]?.sectionName || 'ALL'
                    })
                  }
                >
                  <QrCode size={16} />
                  <span>{strings.startAttendanceQrAction}</span>
                </button>
              ) : null}
              {canManage ? (
                <button type="button" className="btn btn-primary" onClick={() => setShowAddLecture(true)}>
                  <Plus size={16} />
                  <span>{strings.addLectureAction}</span>
                </button>
              ) : null}
            </div>
          </div>

          <CohortTimetableSection
            strings={strings}
            language={language}
            userRole={userRole}
            userProfile={userProfile}
            systemSettings={systemSettings}
            canManage={canManage}
            timetableState={timetableState}
            onRefreshTimetable={onRefreshTimetable}
            onPublishTimetable={onPublishTimetable}
            onDeleteTimetable={onDeleteTimetable}
            onStartAttendanceForSlot={(slot, bundle) => {
              if (!onStartAttendanceQr) return;
              onStartAttendanceQr({
                courseId: 'general_course',
                courseName: slot.subject,
                departmentId: bundle.departmentId || null,
                departmentName: slot.departmentName || bundle.departmentName || null,
                academicYear: slot.academicYear || bundle.academicYear || 'ALL',
                sectionName: slot.sectionScope || 'ALL'
              });
            }}
            onShowToast={onShowToast}
          />

          {scopedLectures.length === 0 ? (
            <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '28px' }}>
              <Video size={38} style={{ color: 'var(--primary)' }} />
              <div style={{ fontWeight: 700 }}>{strings.noLecturesTitle}</div>
            </div>
          ) : (
            scopedLectures.map((lec) => {
              const isLive = lec.status === 'live';
              const isEnded = lec.status === 'ended';
              const scheduledMs = Number(lec.scheduledAt) || 0;
              const isAttended = lectureAttendances.some(
                (att) => att.lectureId === lec.id && att.userId === currentUid
              );
              const canControl =
                userRole === 'SUPER_ADMIN' ||
                userRole === 'ADMIN' ||
                (userRole === 'DOCTOR' &&
                  (lec.doctorId === currentUid ||
                    canManageAcademicItem(userProfile, userRole, {
                      courseId: lec.courseId,
                      departmentId: lec.departmentId,
                      academicYear: lec.academicYear || lec.year
                    })));

              return (
                <div key={lec.id} className={`m3-card ${isLive ? 'accent-secondary' : ''}`}>
                  <div className="row-between" style={{ flexWrap: 'wrap' }}>
                    <div className="chip-row">
                      <span
                        className={`pill ${
                          isLive ? 'pill-error' : isEnded ? 'pill-tertiary' : 'pill-primary'
                        }`}
                      >
                        {isLive ? <span className="live-dot-pulse" /> : null}
                        <span>
                          {isLive
                            ? strings.lectureStatusLive
                            : isEnded
                              ? strings.lectureStatusEnded
                              : strings.lectureStatusScheduled}
                        </span>
                      </span>
                      {isAttended ? (
                        <span className="pill pill-secondary">
                          <CheckCircle2 size={13} />
                          <span>{strings.liveLectureAttendedBadge}</span>
                        </span>
                      ) : null}
                      {scheduledMs > 0 ? (
                        <span className="muted" style={{ fontSize: '0.82rem' }}>
                          {new Date(scheduledMs).toLocaleString()} ({lec.durationMinutes || 60} {strings.minutesShort})
                        </span>
                      ) : null}
                    </div>

                    {canControl ? (
                      <button
                        type="button"
                        className="icon-btn"
                        style={{ color: 'var(--error)' }}
                        title={strings.deleteLabel}
                        onClick={() =>
                          deleteLecture(db, auth, lec.id).catch((e) =>
                            onShowToast(safeUserErrorMessage(e, 'Could not delete lecture.'))
                          )
                        }
                      >
                        <Trash2 size={16} />
                      </button>
                    ) : null}
                  </div>

                  <div style={{ fontWeight: 700, fontSize: '1.08rem' }}>{lec.title}</div>
                  <div className="muted" style={{ fontSize: '0.84rem' }}>
                    {[
                      lec.courseName,
                      lec.doctorName,
                      lec.departmentName,
                      lec.year && lec.year !== 'ALL' ? lec.year : null,
                      lec.section && lec.section !== 'ALL' ? lec.section : null
                    ]
                      .filter(Boolean)
                      .join(' • ')}
                  </div>

                  <div className="row-gap" style={{ flexWrap: 'wrap' }}>
                    {userRole === 'STUDENT' ? (
                      <button
                        type="button"
                        className="btn btn-primary"
                        disabled={!isLive}
                        onClick={() => onJoinLecture?.(lec)}
                      >
                        <Video size={15} />
                        <span>{strings.joinLectureAction}</span>
                      </button>
                    ) : (
                      <>
                        {!isLive ? (
                          <button
                            type="button"
                            className="btn btn-primary"
                            disabled={!canControl}
                            onClick={() =>
                              updateLectureStatus(db, auth, lec, 'live').catch((e) =>
                                onShowToast(safeUserErrorMessage(e, 'Could not start live lecture.'))
                              )
                            }
                          >
                            <Play size={15} />
                            <span>{strings.startLiveAction}</span>
                          </button>
                        ) : (
                          <>
                            <button
                              type="button"
                              className="btn btn-primary"
                              onClick={() => onJoinLecture?.(lec)}
                            >
                              <Video size={15} />
                              <span>{strings.joinLectureAction}</span>
                            </button>
                            {canControl ? (
                              <>
                                <button
                                  type="button"
                                  className="btn btn-tonal"
                                  onClick={() =>
                                    regenerateLectureRoom(db, auth, lec)
                                      .then(() => onShowToast(strings.roomRestartedToast))
                                      .catch((e) =>
                                        onShowToast(safeUserErrorMessage(e, 'Could not restart room.'))
                                      )
                                  }
                                >
                                  <RotateCcw size={14} />
                                  <span>{strings.restartRoomAction}</span>
                                </button>
                                <button
                                  type="button"
                                  className="btn btn-danger-outlined"
                                  onClick={() =>
                                    updateLectureStatus(db, auth, lec, 'ended').catch((e) =>
                                      onShowToast(safeUserErrorMessage(e, 'Could not end lecture.'))
                                    )
                                  }
                                >
                                  <Square size={14} />
                                  <span>{strings.endLectureAction}</span>
                                </button>
                              </>
                            ) : null}
                          </>
                        )}
                        {onStartAttendanceQr ? (
                          <button
                            type="button"
                            className="btn btn-outlined"
                            onClick={() =>
                              onStartAttendanceQr({
                                courseId: lec.courseId || 'general_course',
                                courseName: lec.courseName || lec.title,
                                departmentId: lec.departmentId || null,
                                departmentName: lec.departmentName || null,
                                academicYear: lec.academicYear || lec.year || 'ALL',
                                sectionName: lec.sectionName || lec.section || 'ALL',
                                lectureId: lec.id
                              })
                            }
                          >
                            <QrCode size={14} />
                            <span>{strings.startAttendanceQrAction}</span>
                          </button>
                        ) : null}
                      </>
                    )}
                  </div>
                </div>
              );
            })
          )}

          {canManage && scopedAttendanceSessions.length > 0 ? (
            <div className="m3-card" style={{ gap: '10px', marginTop: '4px' }}>
              <div className="row-gap">
                <QrCode size={18} style={{ color: 'var(--gold)' }} />
                <h4 style={{ margin: 0 }}>{strings.qrAttendanceHistoryTitle}</h4>
              </div>
              {scopedAttendanceSessions.slice(0, 8).map((sess) => {
                const isLiveSess = sess.status === 'active';
                return (
                  <div
                    key={sess.id}
                    className="m3-subsurface"
                    style={{
                      flexDirection: 'row',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      flexWrap: 'wrap',
                      gap: '8px',
                      cursor: 'pointer'
                    }}
                    onClick={() => onOpenAttendanceSession?.(sess)}
                  >
                    <div>
                      <div style={{ fontWeight: 700, fontSize: '0.92rem' }}>{sess.courseName}</div>
                      <div className="muted" style={{ fontSize: '0.78rem' }}>
                        {[sess.sessionDateKey, sess.departmentName, sess.academicYear, sess.sectionName, `${sess.attendanceCount || 0} ${strings.attendeesCountLabel}`]
                          .filter(Boolean)
                          .join(' • ')}
                      </div>
                    </div>
                    <div className="row-gap">
                      <span className={`pill ${isLiveSess ? 'pill-primary' : 'pill-secondary'}`}>
                        {isLiveSess ? strings.lectureStatusLive : strings.lectureStatusEnded}
                      </span>
                      {userRole === 'SUPER_ADMIN' && onDeleteAttendanceSession ? (
                        <button
                          type="button"
                          className="icon-btn"
                          style={{ color: 'var(--error)' }}
                          title={strings.deleteSessionAction}
                          aria-label={strings.deleteSessionAction}
                          onClick={(e) => {
                            e.stopPropagation();
                            setPendingDeleteSession(sess);
                          }}
                        >
                          <Trash2 size={15} />
                        </button>
                      ) : null}
                    </div>
                  </div>
                );
              })}
            </div>
          ) : null}
        </div>
      ) : null}

      {/* 2. PER-SECTION WEEKLY SCHEDULE */}
      {subTab === 'SCHEDULE' ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
            <h3 style={{ margin: 0 }}>{strings.campusScheduleTab}</h3>
            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              {isGovernanceAdmin && systemSettings?.scheduleImportUrl ? (
                <button
                  type="button"
                  className="btn btn-tonal"
                  disabled={syncingSchedule}
                  onClick={handleSyncScheduleUrl}
                >
                  <RefreshCw size={15} />
                  <span>{strings.syncScheduleAction}</span>
                </button>
              ) : null}
              {isGovernanceAdmin ? (
                <button type="button" className="btn btn-tonal" onClick={() => setShowImportSchedule(true)}>
                  <Upload size={15} />
                  <span>{strings.importScheduleAction}</span>
                </button>
              ) : null}
              {canManage ? (
                <button type="button" className="btn btn-primary" onClick={() => setShowAddSchedule(true)}>
                  <Plus size={16} />
                  <span>{strings.addScheduleAction}</span>
                </button>
              ) : null}
            </div>
          </div>

          <div className="chip-scroll">
            <button
              type="button"
              className={`m3-chip ${selectedDayFilter === null ? 'selected' : ''}`}
              onClick={() => setSelectedDayFilter(null)}
            >
              {strings.allTypes}
            </button>
            {DAYS_LIST.map((d) => (
              <button
                key={d.id}
                type="button"
                className={`m3-chip ${selectedDayFilter === d.id ? 'selected' : ''}`}
                onClick={() => setSelectedDayFilter(selectedDayFilter === d.id ? null : d.id)}
              >
                {language === 'ENGLISH' ? d.en : d.ar}
              </button>
            ))}
          </div>

          {scopedSchedule.length === 0 && scopedAssignments.length === 0 ? (
            <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '28px' }}>
              <CalendarDays size={38} style={{ color: 'var(--primary)' }} />
              <div style={{ fontWeight: 700 }}>{strings.noScheduleTitle}</div>
            </div>
          ) : (
            <>
              {scopedSchedule.map((slot) => (
                <div key={slot.id} className="m3-card">
                  <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
                    <div className="chip-row">
                      <span
                        className={`pill ${
                          slot.itemType === 'SECTION'
                            ? 'pill-section'
                            : slot.itemType === 'EXAM'
                              ? 'pill-tertiary'
                              : slot.itemType === 'ASSIGNMENT'
                                ? 'pill-primary'
                                : 'pill-lecture'
                        }`}
                      >
                        {scheduleTypeLabel(slot.itemType)}
                      </span>
                      <span className="pill pill-secondary">{dayLabel(slot.dayOfWeek)}</span>
                      <span className="pill pill-tertiary">
                        {slot.startTimeText}
                        {slot.endTimeText ? ` - ${slot.endTimeText}` : ''}
                      </span>
                    </div>
                    <div className="row-gap">
                      {canManage && onStartAttendanceQr ? (
                        <button
                          type="button"
                          className="btn btn-outlined"
                          style={{ minHeight: '34px', padding: '4px 10px', fontSize: '0.78rem' }}
                          onClick={() =>
                            onStartAttendanceQr({
                              courseId: slot.courseId || 'general_course',
                              courseName: slot.title,
                              departmentId: slot.departmentId || null,
                              departmentName: slot.departmentName || null,
                              academicYear: slot.academicYear || 'ALL',
                              sectionName: slot.sectionName || 'ALL',
                              scheduleItemId: slot.id
                            })
                          }
                          title={strings.startAttendanceQrAction}
                        >
                          <QrCode size={14} />
                          <span>QR</span>
                        </button>
                      ) : null}
                      {canManageAcademicItem(userProfile, userRole, slot) ? (
                        <button
                          type="button"
                          className="icon-btn"
                          style={{ color: 'var(--error)' }}
                          onClick={() =>
                            deleteScheduleItem(db, slot.id).catch((e) =>
                              onShowToast(safeUserErrorMessage(e, 'Could not delete schedule item.'))
                            )
                          }
                        >
                          <Trash2 size={16} />
                        </button>
                      ) : null}
                    </div>
                  </div>
                  <div style={{ fontWeight: 700, fontSize: '1.05rem' }}>{slot.title}</div>
                  <div className="muted" style={{ fontSize: '0.86rem' }}>
                    {[slot.locationOrMode, slot.instructorName, slot.departmentName, slot.academicYear, slot.sectionName]
                      .filter(Boolean)
                      .join(' • ')}
                  </div>
                  {slot.videoUrl ? (
                    <div>
                      <button type="button" className="btn btn-tonal" onClick={() => openExternal(slot.videoUrl)}>
                        <PlayCircle size={15} />
                        <span>{strings.watchVideoAction}</span>
                      </button>
                    </div>
                  ) : null}
                </div>
              ))}

              {scopedAssignments.length > 0 ? (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', marginTop: '6px' }}>
                  <div className="row-gap">
                    <ClipboardList size={18} style={{ color: 'var(--primary)' }} />
                    <h4 style={{ margin: 0 }}>{strings.scheduleAssignmentsSection}</h4>
                  </div>
                  {scopedAssignments.map((item) => {
                    const dueText = item.dueAtMillis ? new Date(item.dueAtMillis).toLocaleString() : '—';
                    return (
                      <div
                        key={item.id}
                        className={`m3-card ${item.isOverdue ? 'accent-error' : ''}`}
                        style={item.isDone ? { opacity: 0.78 } : undefined}
                      >
                        <div className="row-between" style={{ flexWrap: 'wrap' }}>
                          <div className="chip-row">
                            <span
                              className={`pill ${
                                item.isDone
                                  ? 'pill-secondary'
                                  : item.isOverdue
                                    ? 'pill-error'
                                    : item.isDueSoon
                                      ? 'pill-tertiary'
                                      : 'pill-primary'
                              }`}
                            >
                              {item.isDone ? (
                                <CheckCircle2 size={13} />
                              ) : item.isOverdue || item.isDueSoon ? (
                                <AlertTriangle size={13} />
                              ) : (
                                <Clock size={13} />
                              )}
                              <span>
                                {item.isDone
                                  ? strings.completedBadge
                                  : item.isOverdue
                                    ? strings.overdueBadge
                                    : item.isDueSoon
                                      ? strings.dueSoonBadge
                                      : strings.upcomingBadge}
                              </span>
                            </span>
                            {!item.isDone && item.dueAtMillis > 0 ? (
                              <span className={`pill ${item.isOverdue ? 'pill-error' : item.isDueSoon ? 'pill-tertiary' : 'pill-secondary'}`}>
                                ⏳ {formatAssignmentCountdown(item.dueAtMillis, nowMs, isArabic)}
                              </span>
                            ) : null}
                            {item.courseTitle ? (
                              <span className="pill pill-secondary">{item.courseTitle}</span>
                            ) : null}
                          </div>
                        </div>
                        <div
                          style={{
                            fontWeight: 700,
                            fontSize: '1.03rem',
                            textDecoration: item.isDone ? 'line-through' : 'none'
                          }}
                        >
                          {item.title}
                        </div>
                        <div className="muted" style={{ fontSize: '0.83rem' }}>
                          {[dueText, item.academicYear && item.academicYear !== 'ALL' ? item.academicYear : null, item.sectionName]
                            .filter(Boolean)
                            .join(' • ')}
                        </div>
                        <div>
                          <button
                            type="button"
                            className={`btn ${item.isDone ? 'btn-secondary' : 'btn-primary'}`}
                            onClick={() =>
                              toggleAssignmentCompleted(db, auth, item.id, completedIds).catch((e) =>
                                onShowToast(safeUserErrorMessage(e, 'Could not update assignment.'))
                              )
                            }
                          >
                            <CheckCircle2 size={15} />
                            <span>{item.isDone ? strings.completedBadge : strings.markDoneAction}</span>
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              ) : null}
            </>
          )}
        </div>
      ) : null}

      {/* 3. INSTRUCTIONS FOR EVERYONE ("تعليمات للكل") */}
      {subTab === 'INSTRUCTIONS' ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          <div className="row-between">
            <h3 style={{ margin: 0 }}>{strings.instructionsTitle}</h3>
            {canManage ? (
              <button type="button" className="btn btn-primary" onClick={() => setShowAddInstruction(true)}>
                <Plus size={16} />
                <span>{strings.addInstructionAction}</span>
              </button>
            ) : null}
          </div>

          <div
            style={{
              background: '#13172A',
              border: '1px solid rgba(245, 158, 11, 0.35)',
              borderRadius: '14px',
              padding: '16px 18px',
              display: 'flex',
              flexDirection: 'column',
              gap: '10px'
            }}
          >
            <div className="row-gap" style={{ color: '#FDE047', fontWeight: 800, fontSize: '1rem' }}>
              <Info size={18} style={{ color: '#F59E0B', flexShrink: 0 }} />
              <span>{strings.studentGuidelinesCardTitle}</span>
            </div>
            <div
              style={{
                color: '#F1F5F9',
                fontSize: '0.9rem',
                lineHeight: 1.7,
                whiteSpace: 'pre-wrap'
              }}
            >
              {strings.studentGuidelinesBody}
            </div>
          </div>

          {scopedInstructions.length === 0 ? (
            <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '28px' }}>
              <Megaphone size={38} style={{ color: 'var(--primary)' }} />
              <div style={{ fontWeight: 700 }}>{strings.noInstructionsTitle}</div>
            </div>
          ) : (
            scopedInstructions.map((inst) => (
              <div key={inst.id} className={`m3-card ${inst.priority === 'PINNED' ? 'accent-secondary' : ''}`}>
                <div className="row-between">
                  <div className="chip-row">
                    <span
                      className={`pill ${
                        inst.priority === 'PINNED'
                          ? 'pill-primary'
                          : inst.priority === 'IMPORTANT'
                            ? 'pill-tertiary'
                            : 'pill-secondary'
                      }`}
                    >
                      {inst.priority === 'PINNED' ? <Pin size={12} /> : null}
                      <span>
                        {inst.priority === 'PINNED'
                          ? strings.instructionPriorityPinned
                          : inst.priority === 'IMPORTANT'
                            ? strings.instructionPriorityImportant
                            : strings.instructionPriorityNormal}
                      </span>
                    </span>
                    <span className="muted" style={{ fontSize: '0.8rem' }}>
                      {[inst.createdByName, inst.academicYear, inst.sectionName].filter(Boolean).join(' • ')}
                    </span>
                  </div>
                  {canManageAcademicItem(userProfile, userRole, inst) ? (
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ color: 'var(--error)' }}
                      onClick={() =>
                        deleteInstruction(db, inst.id).catch((e) =>
                          onShowToast(safeUserErrorMessage(e, 'Could not delete instruction.'))
                        )
                      }
                    >
                      <Trash2 size={16} />
                    </button>
                  ) : null}
                </div>
                <div style={{ fontWeight: 700, fontSize: '1.06rem' }}>{inst.title}</div>
                <div style={{ lineHeight: 1.6, whiteSpace: 'pre-wrap' }}>{inst.body}</div>
              </div>
            ))
          )}
        </div>
      ) : null}

      {/* 4. HOW TO USE THE APP TUTORIAL */}
      {subTab === 'GUIDE' ? (
        <StudentGuidePlayer
          strings={strings}
          language={language}
          systemSettings={systemSettings}
          onShowToast={onShowToast}
        />
      ) : null}

      {/* 5. FOR FUN: POMODORO TIMER + 12h ROTATING ACADEMIC/TECH TRIVIA */}
      {subTab === 'FUN' ? (
        <ForFunZone
          strings={strings}
          isArabic={isArabic}
          userRole={userRole}
          systemSettings={systemSettings}
          pomodoroState={pomodoroState}
          onStartPomodoro={onStartPomodoro}
          onPausePomodoro={onPausePomodoro}
          onResetPomodoro={onResetPomodoro}
        />
      ) : null}

      {showAddSchedule ? (
        <AddScheduleModal
          strings={strings}
          language={language}
          departments={scopedDepartmentsForDoctor}
          academicSections={academicSections}
          defaultYear={userRole === 'DOCTOR' ? userProfile?.assignedYears?.[0] || '' : ''}
          onClose={() => setShowAddSchedule(false)}
          onSubmit={async (payload) => {
            try {
              await createScheduleItem(db, auth, payload);
              setShowAddSchedule(false);
              onShowToast(strings.addScheduleAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not add schedule item.'));
            }
          }}
        />
      ) : null}

      {showAddLecture ? (
        <CreateLectureModal
          strings={strings}
          language={language}
          departments={scopedDepartmentsForDoctor}
          academicSections={academicSections}
          courses={scopedCoursesForManage}
          defaultYear={userRole === 'DOCTOR' ? userProfile?.assignedYears?.[0] || '' : ''}
          onClose={() => setShowAddLecture(false)}
          onSubmit={async (payload) => {
            try {
              if (payload.perSectionRooms && Array.isArray(payload.targetSections) && payload.targetSections.length > 0) {
                for (const sec of payload.targetSections) {
                  await createLecture(db, auth, {
                    ...payload,
                    title: `${payload.title} (${sec})`.slice(0, 120),
                    sectionName: sec
                  });
                }
              } else {
                await createLecture(db, auth, payload);
              }
              setShowAddLecture(false);
              onShowToast(strings.addLectureAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not create live lecture.'));
            }
          }}
        />
      ) : null}

      {showAddInstruction ? (
        <AddInstructionModal
          strings={strings}
          departments={scopedDepartmentsForDoctor}
          academicSections={academicSections}
          defaultYear={userRole === 'DOCTOR' ? userProfile?.assignedYears?.[0] || '' : ''}
          onClose={() => setShowAddInstruction(false)}
          onSubmit={async (payload) => {
            try {
              await createInstruction(db, auth, payload);
              setShowAddInstruction(false);
              onShowToast(strings.addInstructionAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not post instruction.'));
            }
          }}
        />
      ) : null}
      {showImportSchedule ? (
        <ImportScheduleModal
          strings={strings}
          initialUrl={systemSettings?.scheduleImportUrl || ''}
          onClose={() => setShowImportSchedule(false)}
          onImportFile={async (file) => {
            try {
              const rawRows = await readSpreadsheetFile(file);
              const parsed = parseScheduleRows(rawRows);
              const count = await bulkImportScheduleItems(db, auth, parsed, departments, courses);
              setShowImportSchedule(false);
              onShowToast(`${strings.importScheduleAction}: ${count}`);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not import schedule file.'));
            }
          }}
          onImportUrl={async (url) => {
            try {
              const rawRows = await fetchScheduleRowsFromUrl(url);
              const parsed = parseScheduleRows(rawRows);
              const count = await bulkImportScheduleItems(db, auth, parsed, departments, courses);
              setShowImportSchedule(false);
              onShowToast(`${strings.importScheduleAction}: ${count}`);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not import schedule from URL.'));
            }
          }}
        />
      ) : null}

      {pendingDeleteSession ? (
        <div
          className="modal-backdrop"
          onClick={() => (!deletingSession ? setPendingDeleteSession(null) : null)}
        >
          <div className="modal-panel" style={{ maxWidth: '440px' }} onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: 0, color: 'var(--error)' }}>{strings.deleteSessionConfirmTitle}</h3>
            <div style={{ fontWeight: 700 }}>{pendingDeleteSession.courseName}</div>
            <div className="muted" style={{ fontSize: '0.84rem' }}>
              {[
                pendingDeleteSession.sessionDateKey,
                pendingDeleteSession.departmentName,
                pendingDeleteSession.academicYear,
                pendingDeleteSession.sectionName
              ]
                .filter(Boolean)
                .join(' • ')}
            </div>
            <div className="muted" style={{ lineHeight: 1.55 }}>{strings.deleteSessionConfirmBody}</div>
            <div className="row-between" style={{ justifyContent: 'flex-end' }}>
              <button
                type="button"
                className="btn btn-text"
                disabled={deletingSession}
                onClick={() => setPendingDeleteSession(null)}
              >
                {strings.cancelAction}
              </button>
              <button
                type="button"
                className="btn"
                disabled={deletingSession}
                style={{ background: '#DC2626', color: '#FFFFFF' }}
                onClick={async () => {
                  setDeletingSession(true);
                  try {
                    await onDeleteAttendanceSession?.(pendingDeleteSession);
                    setPendingDeleteSession(null);
                  } finally {
                    setDeletingSession(false);
                  }
                }}
              >
                {deletingSession ? <span className="spinner" /> : strings.deleteSessionAction}
              </button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}

function ImportScheduleModal({ strings, initialUrl = '', onClose, onImportFile, onImportUrl }) {
  const [urlInput, setUrlInput] = useState(initialUrl);
  const [busy, setBusy] = useState(false);

  const pickExcelFile = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.xlsx,.xls,.csv';
    input.onchange = async () => {
      const f = input.files?.[0];
      if (!f) return;
      setBusy(true);
      await onImportFile(f);
      setBusy(false);
    };
    input.click();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-panel" style={{ maxWidth: '540px' }} onClick={(e) => e.stopPropagation()}>
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{strings.importScheduleAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-primary" disabled={busy} onClick={pickExcelFile}>
            <Upload size={16} />
            <span>Excel / CSV</span>
          </button>
          <button
            type="button"
            className="btn btn-tonal"
            onClick={() => downloadScheduleTemplateXlsx().catch(() => {})}
          >
            <Download size={16} />
            <span>{strings.downloadScheduleTemplateAction}</span>
          </button>
        </div>

        <div className="field-group">
          <label className="field-label">{strings.scheduleImportUrlLabel}</label>
          <input
            className="m3-input"
            placeholder="https://docs.google.com/spreadsheets/..."
            value={urlInput}
            onChange={(e) => setUrlInput(e.target.value)}
          />
        </div>

        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={busy || !urlInput.trim()}
            onClick={async () => {
              setBusy(true);
              await onImportUrl(urlInput.trim());
              setBusy(false);
            }}
          >
            <Link2 size={15} />
            <span>{strings.syncScheduleAction}</span>
          </button>
        </div>
      </div>
    </div>
  );
}

function initializeOrRefreshFunRound(
  prevState,
  nowMs,
  { challengeQuestions = [], courses = [], userProfile = null, userRole = 'STUDENT' } = {}
) {
  const roundId = currentRoundId(nowMs);
  if (prevState.activeRoundId === roundId && prevState.activeQuestionIds.length > 0) {
    return prevState;
  }
  const desiredCount = targetQuestionCount(prevState.roundsCompleted);
  const { questions, resetSeen } = selectCurriculumRoundQuestions({
    roundId,
    count: desiredCount,
    seenQuestionIds: prevState.seenQuestionIds,
    challengeQuestions,
    courses,
    userProfile,
    userRole,
    matchesStudentScope
  });
  const questionIds = questions.map((q) => q.id);
  const nextSeen = resetSeen ? questionIds : Array.from(new Set([...prevState.seenQuestionIds, ...questionIds]));
  const nextState = {
    ...prevState,
    activeRoundId: roundId,
    activeQuestionIds: questionIds,
    activeCursor: 0,
    activeRoundCorrect: 0,
    seenQuestionIds: nextSeen
  };
  saveFunState(nextState);
  return nextState;
}

export function ForFunZone({
  strings,
  isArabic,
  userRole = 'STUDENT',
  userProfile = null,
  courses = [],
  challengeQuestions = [],
  systemSettings,
  pomodoroState,
  onStartPomodoro,
  onPausePomodoro,
  onResetPomodoro,
  showInlinePomodoro = true,
  onFunProgressUpdated,
  onNavigateToLeaderboard
}) {
  const focusSecDefault = Math.max(60, (Number(systemSettings?.pomodoroFocusMinutes) || 25) * 60);
  const breakSecDefault = Math.max(60, (Number(systemSettings?.pomodoroBreakMinutes) || 5) * 60);

  const [localFocusMode, setLocalFocusMode] = useState(true);
  const [localSecondsLeft, setLocalSecondsLeft] = useState(focusSecDefault);
  const [localRunning, setLocalRunning] = useState(false);

  const usesLiftedPomodoro = Boolean(pomodoroState && onStartPomodoro && onPausePomodoro && onResetPomodoro);

  useEffect(() => {
    if (usesLiftedPomodoro || localRunning) return undefined;
    setLocalSecondsLeft(localFocusMode ? focusSecDefault : breakSecDefault);
  }, [usesLiftedPomodoro, localRunning, localFocusMode, focusSecDefault, breakSecDefault]);

  useEffect(() => {
    if (usesLiftedPomodoro || !localRunning) return undefined;
    const id = setInterval(() => {
      setLocalSecondsLeft((prev) => {
        if (prev <= 1) {
          const nextFocus = !localFocusMode;
          setLocalFocusMode(nextFocus);
          setLocalRunning(false);
          return nextFocus ? focusSecDefault : breakSecDefault;
        }
        return prev - 1;
      });
    }, 1000);
    return () => clearInterval(id);
  }, [usesLiftedPomodoro, localRunning, localFocusMode, focusSecDefault, breakSecDefault]);

  const effectiveFocus = usesLiftedPomodoro ? pomodoroState.phase !== 'BREAK' : localFocusMode;
  const effectiveRunning = usesLiftedPomodoro ? Boolean(pomodoroState.running) : localRunning;
  const effectiveSecondsLeft = usesLiftedPomodoro
    ? Math.max(0, Number(pomodoroState.remainingSeconds) || 0)
    : localSecondsLeft;

  const mins = String(Math.floor(effectiveSecondsLeft / 60)).padStart(2, '0');
  const secs = String(effectiveSecondsLeft % 60).padStart(2, '0');

  const [funNowMs, setFunNowMs] = useState(() => Date.now());
  const [funState, setFunState] = useState(() =>
    initializeOrRefreshFunRound(loadFunState(), Date.now(), {
      challengeQuestions,
      courses,
      userProfile,
      userRole
    })
  );
  const [selectedOpt, setSelectedOpt] = useState(null);

  // Periodic 12h round tick
  useEffect(() => {
    const id = setInterval(() => {
      const now = Date.now();
      setFunNowMs(now);
      setFunState((prev) =>
        initializeOrRefreshFunRound(prev, now, {
          challengeQuestions,
          courses,
          userProfile,
          userRole
        })
      );
    }, 1000);
    return () => clearInterval(id);
  }, [challengeQuestions, courses, userProfile, userRole]);

  // Upgrade unstarted round automatically once curriculum DB / courses finish syncing
  useEffect(() => {
    setFunState((prev) => {
      const roundId = currentRoundId(Date.now());
      if (prev.activeRoundId !== roundId || prev.activeCursor !== 0 || prev.activeRoundCorrect !== 0) {
        return prev;
      }
      const desiredCount = targetQuestionCount(prev.roundsCompleted);
      const { questions, resetSeen } = selectCurriculumRoundQuestions({
        roundId,
        count: desiredCount,
        seenQuestionIds: prev.seenQuestionIds,
        challengeQuestions,
        courses,
        userProfile,
        userRole,
        matchesStudentScope
      });
      const nextIds = questions.map((q) => q.id);
      if (
        nextIds.length === prev.activeQuestionIds.length &&
        nextIds.every((id, idx) => id === prev.activeQuestionIds[idx])
      ) {
        return prev;
      }
      const nextHasCurriculum = nextIds.some((id) => id.startsWith('cq_') || id.startsWith('course_'));
      const prevHasDb = prev.activeQuestionIds.some((id) => id.startsWith('cq_'));
      if (!nextHasCurriculum && prev.activeQuestionIds.length > 0) return prev;
      if (prevHasDb && !nextIds.some((id) => id.startsWith('cq_'))) return prev;
      const nextSeen = resetSeen ? nextIds : Array.from(new Set([...prev.seenQuestionIds, ...nextIds]));
      const nextState = {
        ...prev,
        activeRoundId: roundId,
        activeQuestionIds: nextIds,
        activeCursor: 0,
        activeRoundCorrect: 0,
        seenQuestionIds: nextSeen
      };
      saveFunState(nextState);
      return nextState;
    });
  }, [challengeQuestions, courses, userProfile, userRole]);

  const roundId = currentRoundId(funNowMs);
  const remainingMs = Math.max(0, nextRefreshMillis(roundId) - funNowMs);
  const countdownText = formatCountdown(remainingMs);
  const roundQuestions = useMemo(
    () =>
      funState.activeQuestionIds
        .map((id) =>
          findCurriculumQuestionById({
            id,
            challengeQuestions,
            courses,
            userProfile,
            userRole,
            matchesStudentScope
          })
        )
        .filter(Boolean),
    [funState.activeQuestionIds, challengeQuestions, courses, userProfile, userRole]
  );
  const isRoundFinished = roundQuestions.length > 0 && funState.activeCursor >= roundQuestions.length;
  const isNewRoundReady = roundId > funState.lastCompletedRoundId;
  const rawCurrentQ = !isRoundFinished ? roundQuestions[funState.activeCursor] || null : null;
  const currentQ = useMemo(
    () =>
      rawCurrentQ
        ? shuffleQuestionOptions(rawCurrentQ, `${funState.activeRoundId}_${funState.roundsCompleted}`)
        : null,
    [rawCurrentQ, funState.activeRoundId, funState.roundsCompleted]
  );

  const commitFunState = (updater, shouldSyncLeaderboard = false) => {
    setFunState((prev) => {
      const next = typeof updater === 'function' ? updater(prev) : updater;
      saveFunState(next);
      if (shouldSyncLeaderboard && onFunProgressUpdated) {
        onFunProgressUpdated(next);
      }
      return next;
    });
  };

  const handleAnswerOption = (idx) => {
    if (selectedOpt !== null || !currentQ) return;
    setSelectedOpt(idx);
    const isCorrect = idx === currentQ.correctIdx;
    commitFunState(
      (prev) => ({
        ...prev,
        activeRoundCorrect: prev.activeRoundCorrect + (isCorrect ? 1 : 0),
        totalXp: prev.totalXp + (isCorrect ? 15 : 5),
        streakCount: isCorrect ? prev.streakCount + 1 : 0
      }),
      true
    );
  };

  const handleNextOrFinish = () => {
    if (!currentQ) return;
    const nextCursor = funState.activeCursor + 1;
    const finishing = nextCursor >= roundQuestions.length;
    setSelectedOpt(null);
    commitFunState(
      (prev) => ({
        ...prev,
        activeCursor: nextCursor,
        roundsCompleted: finishing ? prev.roundsCompleted + 1 : prev.roundsCompleted,
        lastCompletedRoundId: finishing ? roundId : prev.lastCompletedRoundId,
        totalXp: finishing ? prev.totalXp + 25 : prev.totalXp
      }),
      finishing
    );
  };

  const handleStartBonusRound = () => {
    if (userRole === 'STUDENT') return;
    const nextCount = targetQuestionCount(funState.roundsCompleted);
    const { questions, resetSeen } = selectCurriculumRoundQuestions({
      roundId: roundId + funState.roundsCompleted,
      count: nextCount,
      seenQuestionIds: funState.seenQuestionIds,
      challengeQuestions,
      courses,
      userProfile,
      userRole,
      matchesStudentScope
    });
    const ids = questions.map((q) => q.id);
    const nextSeen = resetSeen ? ids : Array.from(new Set([...funState.seenQuestionIds, ...ids]));
    setSelectedOpt(null);
    commitFunState((prev) => ({
      ...prev,
      activeRoundId: roundId,
      activeQuestionIds: ids,
      activeCursor: 0,
      activeRoundCorrect: 0,
      seenQuestionIds: nextSeen
    }));
  };

  const explanationText = currentQ ? defaultExplanation(currentQ, isArabic) : '';

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {showInlinePomodoro ? (
        <div className="m3-card accent-secondary">
          <div className="row-between">
            <div className="row-gap">
              <Clock size={20} style={{ color: 'var(--primary)' }} />
              <h3 style={{ margin: 0 }}>{strings.pomodoroTitle}</h3>
            </div>
            <span className="pill pill-primary">
              {effectiveFocus ? strings.pomodoroFocusPhase : strings.pomodoroBreakPhase}
            </span>
          </div>

          <div style={{ fontSize: '2.6rem', fontWeight: 800, textAlign: 'center', letterSpacing: '0.04em' }}>
            {mins}:{secs}
          </div>

          <div className="row-gap" style={{ justifyContent: 'center' }}>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => {
                if (usesLiftedPomodoro) {
                  if (effectiveRunning) onPausePomodoro();
                  else onStartPomodoro();
                } else {
                  setLocalRunning(!localRunning);
                }
              }}
            >
              {effectiveRunning ? <Pause size={16} /> : <Play size={16} />}
              <span>{effectiveRunning ? strings.pauseTimerAction : strings.startTimerAction}</span>
            </button>
            <button
              type="button"
              className="btn btn-outlined"
              onClick={() => {
                if (usesLiftedPomodoro) {
                  onResetPomodoro();
                } else {
                  setLocalRunning(false);
                  setLocalFocusMode(true);
                  setLocalSecondsLeft(focusSecDefault);
                }
              }}
            >
              <RotateCcw size={16} />
              <span>{strings.resetTimerAction}</span>
            </button>
          </div>
        </div>
      ) : null}

      <div className="m3-card">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <Sparkles size={20} style={{ color: 'var(--tertiary)' }} />
            <div>
              <h3 style={{ margin: 0 }}>{strings.triviaTitle}</h3>
              <div className="muted" style={{ fontSize: '0.78rem' }}>
                {strings.roundRefreshInLabel}: {countdownText}
              </div>
            </div>
          </div>
          <div className="chip-row">
            {isNewRoundReady && !isRoundFinished ? (
              <span className="pill pill-secondary">{strings.newRoundReadyBadge}</span>
            ) : null}
            <span className="pill pill-primary">XP {funState.totalXp}</span>
            <span className="pill pill-tertiary">
              <Trophy size={13} />
              <span>
                {strings.triviaStreakLabel}: {funState.streakCount}
              </span>
            </span>
          </div>
        </div>

        {isRoundFinished ? (
          <div className="m3-subsurface" style={{ alignItems: 'center', textAlign: 'center', gap: '10px', padding: '18px' }}>
            <Trophy size={34} style={{ color: 'var(--primary)' }} />
            <div style={{ fontWeight: 800, fontSize: '1.08rem' }}>{strings.triviaRoundCompleteTitle}</div>
            <div className="muted">
              {strings.triviaScoreLabel}: {funState.activeRoundCorrect} / {roundQuestions.length} • +25 XP
            </div>
            <div className="row-gap" style={{ flexWrap: 'wrap', justifyContent: 'center' }}>
              {userRole !== 'STUDENT' ? (
                <button type="button" className="btn btn-primary" onClick={handleStartBonusRound}>
                  <RotateCcw size={15} />
                  <span>{strings.triviaStartRoundAction}</span>
                </button>
              ) : (
                <div className="pill pill-tertiary" style={{ padding: '8px 12px', borderRadius: '10px', fontSize: '0.84rem' }}>
                  <Clock size={14} />
                  <span>{strings.nextRoundTimerOnlyHint} ({countdownText})</span>
                </div>
              )}
              {onNavigateToLeaderboard ? (
                <button type="button" className="btn btn-tonal" onClick={onNavigateToLeaderboard}>
                  <Trophy size={15} />
                  <span>{strings.viewLeaderboardAction}</span>
                </button>
              ) : null}
            </div>
          </div>
        ) : currentQ ? (
          <>
            <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
              <span className="muted" style={{ fontSize: '0.84rem', fontWeight: 800 }}>
                {strings.questionWordLabel} {funState.activeCursor + 1} {strings.ofWordLabel} {roundQuestions.length} •{' '}
                <span style={{ color: 'var(--amber)' }}>
                  {isArabic ? currentQ.categoryAr : currentQ.categoryEn}
                </span>
              </span>
              <span className="pill pill-secondary">
                {isArabic ? currentQ.categoryAr : currentQ.categoryEn}
              </span>
            </div>

            <div style={{ fontWeight: 700, fontSize: '1.04rem', lineHeight: 1.5 }}>
              {isArabic ? currentQ.qAr : currentQ.qEn}
            </div>

            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {(isArabic ? currentQ.optionsAr : currentQ.optionsEn).map((opt, idx) => {
                const answered = selectedOpt !== null;
                const isCorrect = idx === currentQ.correctIdx;
                const isChosen = idx === selectedOpt;
                return (
                  <button
                    key={`${opt}_${idx}`}
                    type="button"
                    className={`btn ${
                      answered
                        ? isCorrect
                          ? 'btn-secondary'
                          : isChosen
                            ? 'btn-danger-outlined'
                            : 'btn-outlined'
                        : 'btn-outlined'
                    }`}
                    style={{ justifyContent: 'space-between', textAlign: 'start' }}
                    onClick={() => handleAnswerOption(idx)}
                  >
                    <span>{opt}</span>
                    {answered && isCorrect ? <CheckCircle2 size={16} /> : null}
                  </button>
                );
              })}
            </div>

            {selectedOpt !== null && explanationText ? (
              <div className="explanation-callout">
                <div style={{ fontWeight: 800, fontSize: '0.82rem', color: 'var(--amber)' }}>
                  {strings.questionExplanationLabel}
                </div>
                <div style={{ fontSize: '0.9rem', lineHeight: 1.5 }}>{explanationText}</div>
              </div>
            ) : null}

            {selectedOpt !== null ? (
              <button type="button" className="btn btn-tonal" onClick={handleNextOrFinish}>
                {funState.activeCursor + 1 >= roundQuestions.length
                  ? strings.triviaRoundCompleteTitle
                  : strings.triviaNextQuestion}
              </button>
            ) : null}
          </>
        ) : null}
      </div>
    </div>
  );
}

function AddScheduleModal({
  strings,
  language,
  departments,
  academicSections = [],
  defaultYear = '',
  onClose,
  onSubmit
}) {
  const [title, setTitle] = useState('');
  const [itemType, setItemType] = useState('LECTURE');
  const [dayOfWeek, setDayOfWeek] = useState(0);
  const [startTimeText, setStartTimeText] = useState('09:00 AM');
  const [endTimeText, setEndTimeText] = useState('11:00 AM');
  const [locationOrMode, setLocationOrMode] = useState('');
  const [instructorName, setInstructorName] = useState('');
  const [deptId, setDeptId] = useState(departments[0]?.id || '');
  const [year, setYear] = useState(defaultYear || departments[0]?.years?.[0] || '');
  const [sectionName, setSectionName] = useState('');
  const [videoUrl, setVideoUrl] = useState('');
  const chosenDept = departments.find((d) => d.id === deptId) || null;
  const sectionSuggestions = useMemo(
    () => resolveSectionSuggestions(academicSections, deptId, year),
    [academicSections, deptId, year]
  );

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={(e) => {
          e.preventDefault();
          onSubmit({
            title,
            itemType,
            dayOfWeek,
            startTimeText,
            endTimeText,
            locationOrMode,
            instructorName,
            departmentId: chosenDept?.id || null,
            departmentName: chosenDept?.name || null,
            academicYear: year || null,
            sectionName: sectionName || null,
            videoUrl
          });
        }}
      >
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{strings.addScheduleAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose}><X size={18} /></button>
        </div>

        <div className="chip-scroll">
          {['LECTURE', 'SECTION', 'ASSIGNMENT', 'EXAM'].map((t) => (
            <button key={t} type="button" className={`m3-chip ${itemType === t ? 'selected' : ''}`} onClick={() => setItemType(t)}>
              {t === 'SECTION' ? strings.scheduleTypeSection : t === 'ASSIGNMENT' ? strings.scheduleTypeAssignment : t === 'EXAM' ? strings.scheduleTypeExam : strings.scheduleTypeLecture}
            </button>
          ))}
        </div>

        <div className="field-group">
          <label className="field-label">{strings.courseTitleLabel}</label>
          <input className="m3-input" value={title} onChange={(e) => setTitle(e.target.value)} required />
        </div>

        <div className="field-group">
          <label className="field-label">{strings.dayOfWeekLabel}</label>
          <select className="m3-input" value={dayOfWeek} onChange={(e) => setDayOfWeek(Number(e.target.value))}>
            {DAYS_LIST.map((d) => (
              <option key={d.id} value={d.id}>{language === 'ENGLISH' ? d.en : d.ar}</option>
            ))}
          </select>
        </div>

        <div className="row-gap">
          <div className="field-group">
            <label className="field-label">{strings.startTimeLabel}</label>
            <input className="m3-input" maxLength={20} value={startTimeText} onChange={(e) => setStartTimeText(e.target.value)} required />
          </div>
          <div className="field-group">
            <label className="field-label">{strings.endTimeLabel}</label>
            <input className="m3-input" maxLength={20} value={endTimeText} onChange={(e) => setEndTimeText(e.target.value)} required />
          </div>
        </div>

        <div className="row-gap">
          <div className="field-group">
            <label className="field-label">{strings.locationOrHallLabel}</label>
            <input className="m3-input" value={locationOrMode} onChange={(e) => setLocationOrMode(e.target.value)} required />
          </div>
          <div className="field-group">
            <label className="field-label">{strings.instructorLabel}</label>
            <input className="m3-input" value={instructorName} onChange={(e) => setInstructorName(e.target.value)} />
          </div>
        </div>

        {departments.length > 0 ? (
          <select className="m3-input" value={deptId} onChange={(e) => setDeptId(e.target.value)}>
            <option value="">{strings.allDepartments}</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        ) : null}

        <div className="row-gap">
          <input className="m3-input" placeholder={strings.allYears} value={year} onChange={(e) => setYear(e.target.value)} />
          <input className="m3-input" placeholder={strings.allSectionsOption} value={sectionName} onChange={(e) => setSectionName(e.target.value)} />
        </div>

        <div className="chip-scroll">
          <button
            type="button"
            className={`m3-chip ${!sectionName.trim() ? 'selected' : ''}`}
            onClick={() => setSectionName('')}
          >
            {strings.allSectionsOption}
          </button>
          {sectionSuggestions.map((sec) => (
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

        <input className="m3-input" placeholder={strings.lectureVideoUrlLabel} value={videoUrl} onChange={(e) => setVideoUrl(e.target.value)} />

        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>{strings.cancelAction}</button>
          <button type="submit" className="btn btn-primary">{strings.publishAction}</button>
        </div>
      </form>
    </div>
  );
}

function CreateLectureModal({
  strings,
  language,
  departments,
  academicSections = [],
  courses = [],
  defaultYear = '',
  onClose,
  onSubmit
}) {
  const [title, setTitle] = useState('');
  const [courseId, setCourseId] = useState('');
  const [courseName, setCourseName] = useState(courses[0]?.title || '');
  const [scheduledStr, setScheduledStr] = useState('');
  const [durationMinutes, setDurationMinutes] = useState(60);
  const [startLiveImmediately, setStartLiveImmediately] = useState(false);
  const [perSectionRooms, setPerSectionRooms] = useState(false);
  const [deptId, setDeptId] = useState(departments[0]?.id || '');
  const [year, setYear] = useState(defaultYear || departments[0]?.years?.[0] || '');
  const [sectionName, setSectionName] = useState('');
  const [saving, setSaving] = useState(false);

  const chosenDept = departments.find((d) => d.id === deptId) || null;
  const sectionSuggestions = useMemo(
    () => resolveSectionSuggestions(academicSections, deptId, year),
    [academicSections, deptId, year]
  );

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSaving(true);
          const whenMs = scheduledStr ? new Date(scheduledStr).getTime() : Date.now();
          await onSubmit({
            title,
            courseName,
            courseId,
            scheduledAt: Number.isNaN(whenMs) ? Date.now() : whenMs,
            durationMinutes,
            startLiveImmediately,
            perSectionRooms,
            targetSections: sectionSuggestions,
            departmentId: chosenDept?.id || null,
            departmentName: chosenDept?.name || null,
            academicYear: year || null,
            sectionName: sectionName || null
          });
          setSaving(false);
        }}
      >
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{strings.addLectureAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose}><X size={18} /></button>
        </div>

        <div className="field-group">
          <label className="field-label">{strings.lectureTitleLabel}</label>
          <input className="m3-input" value={title} onChange={(e) => setTitle(e.target.value)} required />
        </div>

        {courses.length > 0 ? (
          <div className="field-group">
            <label className="field-label">{strings.selectCourseLabel}</label>
            <select
              className="m3-input"
              value={courseId}
              onChange={(e) => {
                const c = courses.find((x) => x.id === e.target.value);
                setCourseId(e.target.value);
                if (c) {
                  setCourseName(c.title || '');
                  if (c.departmentId) setDeptId(c.departmentId);
                  if (c.academicYear && c.academicYear !== 'ALL') setYear(c.academicYear);
                  if (c.sectionName) setSectionName(c.sectionName);
                }
              }}
            >
              <option value="">—</option>
              {courses.map((c) => <option key={c.id} value={c.id}>{c.title}</option>)}
            </select>
          </div>
        ) : null}

        <div className="field-group">
          <label className="field-label">{strings.lectureCourseLabel}</label>
          <input className="m3-input" value={courseName} onChange={(e) => setCourseName(e.target.value)} required />
        </div>

        <div className="row-gap">
          <div className="field-group" style={{ flex: 1 }}>
            <label className="field-label">{strings.lectureScheduledAtLabel}</label>
            <input type="datetime-local" className="m3-input" value={scheduledStr} onChange={(e) => setScheduledStr(e.target.value)} />
          </div>
          <div className="field-group" style={{ width: '130px' }}>
            <label className="field-label">{strings.lectureDurationLabel}</label>
            <input type="number" min={10} max={360} className="m3-input" value={durationMinutes} onChange={(e) => setDurationMinutes(e.target.value)} />
          </div>
        </div>

        {departments.length > 0 ? (
          <select className="m3-input" value={deptId} onChange={(e) => setDeptId(e.target.value)}>
            <option value="">{strings.allDepartments}</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        ) : null}

        <div className="row-gap">
          <input className="m3-input" placeholder={strings.allYears} value={year} onChange={(e) => setYear(e.target.value)} />
          <input
            className="m3-input"
            placeholder={strings.allSectionsOption}
            value={sectionName}
            disabled={perSectionRooms}
            onChange={(e) => setSectionName(e.target.value)}
          />
        </div>

        {!perSectionRooms ? (
          <div className="chip-scroll">
            <button
              type="button"
              className={`m3-chip ${!sectionName.trim() ? 'selected' : ''}`}
              onClick={() => setSectionName('')}
            >
              {strings.allSectionsOption}
            </button>
            {sectionSuggestions.map((sec) => (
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
        ) : null}

        <label className="row-gap" style={{ cursor: 'pointer' }}>
          <input
            type="checkbox"
            checked={perSectionRooms}
            onChange={(e) => setPerSectionRooms(e.target.checked)}
            style={{ width: '18px', height: '18px' }}
          />
          <span>
            {language === 'ENGLISH'
              ? `Create separate room per section (${sectionSuggestions.length})`
              : `إنشاء غرفة مستقلة لكل سكشن (${sectionSuggestions.length})`}
          </span>
        </label>

        <label className="row-gap" style={{ cursor: 'pointer' }}>
          <input
            type="checkbox"
            checked={startLiveImmediately}
            onChange={(e) => setStartLiveImmediately(e.target.checked)}
            style={{ width: '18px', height: '18px' }}
          />
          <span>{strings.lectureStartLiveNowLabel}</span>
        </label>

        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>{strings.cancelAction}</button>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? <span className="spinner" /> : strings.publishAction}
          </button>
        </div>
      </form>
    </div>
  );
}

function AddInstructionModal({
  strings,
  departments,
  academicSections = [],
  defaultYear = '',
  onClose,
  onSubmit
}) {
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [priority, setPriority] = useState('NORMAL');
  const [deptId, setDeptId] = useState(departments[0]?.id || '');
  const [year, setYear] = useState(defaultYear || departments[0]?.years?.[0] || '');
  const [sectionName, setSectionName] = useState('');
  const chosenDept = departments.find((d) => d.id === deptId) || null;
  const sectionSuggestions = useMemo(
    () => resolveSectionSuggestions(academicSections, deptId, year),
    [academicSections, deptId, year]
  );

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={(e) => {
          e.preventDefault();
          onSubmit({
            title,
            body,
            priority,
            departmentId: chosenDept?.id || null,
            departmentName: chosenDept?.name || null,
            academicYear: year || null,
            sectionName: sectionName || null
          });
        }}
      >
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{strings.addInstructionAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose}><X size={18} /></button>
        </div>
        <div className="chip-scroll">
          {[
            { id: 'NORMAL', label: strings.instructionPriorityNormal },
            { id: 'IMPORTANT', label: strings.instructionPriorityImportant },
            { id: 'PINNED', label: strings.instructionPriorityPinned }
          ].map((p) => (
            <button key={p.id} type="button" className={`m3-chip ${priority === p.id ? 'selected' : ''}`} onClick={() => setPriority(p.id)}>
              {p.label}
            </button>
          ))}
        </div>
        <input className="m3-input" placeholder={strings.notificationTitleLabel} value={title} onChange={(e) => setTitle(e.target.value)} required />
        <textarea className="m3-textarea" rows={4} placeholder={strings.notificationBodyLabel} value={body} onChange={(e) => setBody(e.target.value)} required />
        {departments.length > 0 ? (
          <select className="m3-input" value={deptId} onChange={(e) => setDeptId(e.target.value)}>
            <option value="">{strings.allDepartments}</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        ) : null}
        <div className="row-gap">
          <input className="m3-input" placeholder={strings.allYears} value={year} onChange={(e) => setYear(e.target.value)} />
          <input className="m3-input" placeholder={strings.allSectionsOption} value={sectionName} onChange={(e) => setSectionName(e.target.value)} />
        </div>
        <div className="chip-scroll">
          <button
            type="button"
            className={`m3-chip ${!sectionName.trim() ? 'selected' : ''}`}
            onClick={() => setSectionName('')}
          >
            {strings.allSectionsOption}
          </button>
          {sectionSuggestions.map((sec) => (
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
          <button type="submit" className="btn btn-primary">{strings.publishAction}</button>
        </div>
      </form>
    </div>
  );
}
