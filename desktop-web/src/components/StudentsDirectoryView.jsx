import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  BookOpenCheck,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  QrCode,
  Search,
  Users,
  Video,
  X
} from 'lucide-react';
import { normalizeUserRole } from '../data/firestoreService';
import { computeStudentProgress, matchesDoctorStudent } from '../data/progressCalculator';

function formatLastActive(ms, neverLabel) {
  const num = Number(ms) || 0;
  if (num <= 0) return neverLabel;
  try {
    return new Date(num).toLocaleString();
  } catch {
    return neverLabel;
  }
}

function SmallProgressRing({ percent = 0, isWarning = false }) {
  const clamped = Math.max(0, Math.min(100, Number(percent) || 0));
  const r = 18;
  const c = 2 * Math.PI * r;
  const offset = c * (1 - clamped / 100);
  const strokeColor = isWarning ? 'var(--error)' : 'var(--gold)';
  return (
    <div style={{ position: 'relative', width: '46px', height: '46px', flexShrink: 0 }}>
      <svg width="46" height="46" viewBox="0 0 46 46">
        <circle cx="23" cy="23" r={r} fill="none" stroke="rgba(255,255,255,0.12)" strokeWidth="4.5" />
        <circle
          cx="23"
          cy="23"
          r={r}
          fill="none"
          stroke={strokeColor}
          strokeWidth="4.5"
          strokeLinecap="round"
          strokeDasharray={c}
          strokeDashoffset={offset}
          transform="rotate(-90 23 23)"
        />
      </svg>
      <div
        style={{
          position: 'absolute',
          inset: 0,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          fontSize: '0.68rem',
          fontWeight: 800,
          color: isWarning ? 'var(--error)' : 'var(--text-primary)'
        }}
      >
        {clamped}%
      </div>
    </div>
  );
}

export default function StudentsDirectoryView({
  strings,
  userRole,
  userProfile,
  systemSettings = null,
  usersDirectory = [],
  courses = [],
  assignments = [],
  submissions = [],
  quizzes = [],
  attempts = [],
  lectures = [],
  lectureAttendances = [],
  attendanceSessions = [],
  attendanceRecords = []
}) {
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedYear, setSelectedYear] = useState(null);
  const [selectedSection, setSelectedSection] = useState(null);
  const [atRiskOnly, setAtRiskOnly] = useState(false);
  const [selectedStudent, setSelectedStudent] = useState(null);
  const [detailCourseId, setDetailCourseId] = useState(null);
  const showAttendance = systemSettings?.showAttendanceInProgress !== false;
  const attendanceWeight = systemSettings?.progressAttendanceWeight ?? 25;

  const doctorScopeProfile = userRole === 'DOCTOR' ? userProfile : null;

  const visibleStudents = useMemo(() => {
    return usersDirectory
      .filter((u) => normalizeUserRole(u.role) === 'STUDENT')
      .filter((u) => {
        if (userRole === 'DOCTOR') {
          return matchesDoctorStudent(userProfile, u, courses);
        }
        return true;
      });
  }, [usersDirectory, userRole, userProfile, courses]);

  const availableYears = useMemo(() => {
    const set = new Set();
    visibleStudents.forEach((s) => {
      if (s.academicYear) set.add(s.academicYear);
    });
    return Array.from(set).sort();
  }, [visibleStudents]);

  const availableSections = useMemo(() => {
    const set = new Set();
    visibleStudents.forEach((s) => {
      if ((!selectedYear || s.academicYear === selectedYear) && s.sectionName) {
        set.add(s.sectionName);
      }
    });
    return Array.from(set).sort();
  }, [visibleStudents, selectedYear]);

  const studentRows = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return visibleStudents
      .map((student) => ({
        student,
        summary: computeStudentProgress({
          studentProfile: student,
          allCourses: courses,
          allAssignments: assignments,
          allSubmissions: submissions,
          allQuizzes: quizzes,
          allAttempts: attempts,
          allLectures: lectures,
          allLectureAttendances: lectureAttendances,
          allAttendanceSessions: attendanceSessions,
          allAttendanceRecords: attendanceRecords,
          showAttendanceInProgress: showAttendance,
          progressAttendanceWeight: attendanceWeight,
          doctorProfile: doctorScopeProfile
        })
      }))
      .filter(({ student, summary }) => {
        if (selectedYear && student.academicYear !== selectedYear) return false;
        if (selectedSection && student.sectionName !== selectedSection) return false;
        if (atRiskOnly && !summary.isAtRisk) return false;
        if (
          q &&
          !String(student.displayName || '').toLowerCase().includes(q) &&
          !String(student.studentCode || '').toLowerCase().includes(q)
        ) {
          return false;
        }
        return true;
      })
      .sort((a, b) => Number(b.summary.isAtRisk) - Number(a.summary.isAtRisk) || b.summary.overallPct - a.summary.overallPct);
  }, [
    visibleStudents,
    courses,
    assignments,
    submissions,
    quizzes,
    attempts,
    lectures,
    lectureAttendances,
    attendanceSessions,
    attendanceRecords,
    showAttendance,
    attendanceWeight,
    doctorScopeProfile,
    selectedYear,
    selectedSection,
    atRiskOnly,
    searchQuery
  ]);

  const detailProgress = useMemo(() => {
    if (!selectedStudent) return null;
    return computeStudentProgress({
      studentProfile: selectedStudent,
      allCourses: courses,
      allAssignments: assignments,
      allSubmissions: submissions,
      allQuizzes: quizzes,
      allAttempts: attempts,
      allLectures: lectures,
      allLectureAttendances: lectureAttendances,
      allAttendanceSessions: attendanceSessions,
      allAttendanceRecords: attendanceRecords,
      showAttendanceInProgress: showAttendance,
      progressAttendanceWeight: attendanceWeight,
      doctorProfile: doctorScopeProfile,
      filterCourseId: detailCourseId
    });
  }, [
    selectedStudent,
    courses,
    assignments,
    submissions,
    quizzes,
    attempts,
    lectures,
    lectureAttendances,
    attendanceSessions,
    attendanceRecords,
    showAttendance,
    attendanceWeight,
    doctorScopeProfile,
    detailCourseId
  ]);

  const allStudentScopedCourses = useMemo(() => {
    if (!selectedStudent) return [];
    return computeStudentProgress({
      studentProfile: selectedStudent,
      allCourses: courses,
      allAssignments: assignments,
      allSubmissions: submissions,
      allQuizzes: quizzes,
      allAttempts: attempts,
      allLectures: lectures,
      allLectureAttendances: lectureAttendances,
      allAttendanceSessions: attendanceSessions,
      allAttendanceRecords: attendanceRecords,
      showAttendanceInProgress: showAttendance,
      progressAttendanceWeight: attendanceWeight,
      doctorProfile: doctorScopeProfile
    }).scopedCourses;
  }, [
    selectedStudent,
    courses,
    assignments,
    submissions,
    quizzes,
    attempts,
    lectures,
    lectureAttendances,
    attendanceSessions,
    attendanceRecords,
    showAttendance,
    attendanceWeight,
    doctorScopeProfile
  ]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      <div className="m3-card accent-secondary">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <Users size={22} style={{ color: 'var(--primary)' }} />
            <div>
              <div style={{ fontWeight: 800, fontSize: '1.1rem' }}>{strings.studentsDirectoryTitle}</div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.studentsDirectorySub}</div>
            </div>
          </div>
          <span className="pill pill-primary">
            {studentRows.length} / {visibleStudents.length}
          </span>
        </div>

        {userRole === 'DOCTOR' ? (
          <div className="pill pill-secondary" style={{ borderRadius: '10px', padding: '8px 12px', fontSize: '0.82rem' }}>
            {strings.doctorScopedReportNote}
          </div>
        ) : null}

        <div style={{ position: 'relative' }}>
          <Search
            size={16}
            style={{
              position: 'absolute',
              top: '50%',
              insetInlineStart: '12px',
              transform: 'translateY(-50%)',
              color: 'var(--text-secondary)'
            }}
          />
          <input
            className="m3-input"
            style={{ paddingInlineStart: '36px' }}
            placeholder={strings.searchStudentsHint}
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
          />
        </div>

        <div className="chip-scroll">
          <button
            type="button"
            className={`m3-chip ${atRiskOnly ? 'selected' : ''}`}
            onClick={() => setAtRiskOnly(!atRiskOnly)}
          >
            <AlertTriangle size={14} />
            <span>{strings.atRiskFilterLabel}</span>
          </button>

          {availableYears.map((yr) => (
            <button
              key={yr}
              type="button"
              className={`m3-chip ${selectedYear === yr ? 'selected' : ''}`}
              onClick={() => {
                setSelectedYear(selectedYear === yr ? null : yr);
                setSelectedSection(null);
              }}
            >
              {yr}
            </button>
          ))}

          {availableSections.map((sec) => (
            <button
              key={sec}
              type="button"
              className={`m3-chip ${selectedSection === sec ? 'selected' : ''}`}
              onClick={() => setSelectedSection(selectedSection === sec ? null : sec)}
            >
              {sec}
            </button>
          ))}
        </div>
      </div>

      {studentRows.length === 0 ? (
        <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '32px 20px' }}>
          <Users size={40} style={{ color: 'var(--primary)' }} />
          <div style={{ fontWeight: 700 }}>{strings.noStudentsFoundTitle}</div>
        </div>
      ) : (
        studentRows.map(({ student, summary }) => (
          <div
            key={student.userId}
            className={`m3-card ${summary.isAtRisk ? 'accent-error' : ''}`}
            style={{ cursor: 'pointer', gap: '10px' }}
            onClick={() => {
              setSelectedStudent(student);
              setDetailCourseId(null);
            }}
          >
            <div className="row-between" style={{ flexWrap: 'wrap' }}>
              <div>
                <div style={{ fontWeight: 800, fontSize: '1.04rem' }}>
                  {student.displayName}
                  {student.studentCode ? ` (#${student.studentCode})` : ''}
                </div>
                <div className="muted" style={{ fontSize: '0.82rem' }}>
                  {[student.departmentName, student.academicYear, student.sectionName].filter(Boolean).join(' • ') ||
                    strings.unassignedDept}
                </div>
              </div>
              <div className="chip-row" style={{ alignItems: 'center' }}>
                {summary.isAtRisk ? (
                  <span className="pill pill-error">
                    <AlertTriangle size={13} />
                    <span>{strings.atRiskBadge}</span>
                  </span>
                ) : null}
                <SmallProgressRing percent={summary.overallPct} isWarning={summary.isAtRisk} />
              </div>
            </div>

            <div className="m3-progress-track">
              <div
                className="m3-progress-fill"
                style={{
                  width: `${summary.overallPct}%`,
                  background: summary.isAtRisk ? 'var(--error)' : 'var(--primary)'
                }}
              />
            </div>

            <div className="chip-row" style={{ fontSize: '0.82rem' }}>
              <span className="pill pill-secondary">
                {strings.progressQuizzesLabel}: {summary.solvedQuizzes}/{summary.totalQuizzes}
              </span>
              <span className="pill pill-secondary">
                {strings.progressAssignmentsLabel}: {summary.completedAssignments}/{summary.totalAssignments}
              </span>
              <span className="pill pill-secondary">
                {strings.progressLecturesLabel}: {summary.followedLectures}/{summary.totalLectures}
              </span>
              {summary.totalQrSessions > 0 ? (
                <span className="pill pill-primary">
                  {strings.attendanceRateLabel}: {summary.qrAttendancePct}% ({summary.attendedQrSessions}/{summary.totalQrSessions})
                </span>
              ) : null}
              {summary.overdueAssignments > 0 ? (
                <span className="pill pill-error">
                  {strings.overdueAssignmentsCountLabel}: {summary.overdueAssignments}
                </span>
              ) : null}
              <span className="muted" style={{ marginInlineStart: 'auto' }}>
                {strings.lastActiveLabel}: {formatLastActive(student.lastActiveAtMillis, strings.neverActiveLabel)}
              </span>
            </div>
          </div>
        ))
      )}

      {/* Per-Student Detail Modal */}
      {selectedStudent && detailProgress ? (
        <div className="modal-backdrop" onClick={() => setSelectedStudent(null)}>
          <div
            className="modal-panel"
            style={{ maxWidth: '720px', maxHeight: '88vh', overflowY: 'auto' }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="row-between">
              <div>
                <h3 style={{ margin: 0 }}>
                  {selectedStudent.displayName}
                  {selectedStudent.studentCode ? ` (#${selectedStudent.studentCode})` : ''}
                </h3>
                <div className="muted" style={{ fontSize: '0.82rem' }}>
                  {[selectedStudent.departmentName, selectedStudent.academicYear, selectedStudent.sectionName]
                    .filter(Boolean)
                    .join(' • ') || strings.unassignedDept}
                </div>
              </div>
              <button type="button" className="icon-btn" onClick={() => setSelectedStudent(null)}>
                <X size={18} />
              </button>
            </div>

            {detailProgress.isAtRisk ? (
              <div className="pill pill-error" style={{ borderRadius: '10px', padding: '10px 12px' }}>
                <AlertTriangle size={16} />
                <span>{strings.atRiskBannerText}</span>
              </div>
            ) : null}

            <div className="muted" style={{ fontSize: '0.82rem' }}>
              <Clock size={14} style={{ verticalAlign: 'middle', marginInlineEnd: '6px' }} />
              {strings.lastActiveLabel}: {formatLastActive(selectedStudent.lastActiveAtMillis, strings.neverActiveLabel)}
            </div>

            {allStudentScopedCourses.length > 0 ? (
              <div className="chip-scroll">
                <button
                  type="button"
                  className={`m3-chip ${detailCourseId === null ? 'selected' : ''}`}
                  onClick={() => setDetailCourseId(null)}
                >
                  {strings.allTypes}
                </button>
                {allStudentScopedCourses.map((c) => (
                  <button
                    key={c.id}
                    type="button"
                    className={`m3-chip ${detailCourseId === c.id ? 'selected' : ''}`}
                    onClick={() => setDetailCourseId(detailCourseId === c.id ? null : c.id)}
                  >
                    {c.title}
                  </button>
                ))}
              </div>
            ) : null}

            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(135px, 1fr))',
                gap: '8px'
              }}
            >
              <div className="m3-subsurface">
                <span className="muted" style={{ fontSize: '0.78rem' }}>{strings.progressDashboardTitle}</span>
                <strong style={{ fontSize: '1.1rem', color: 'var(--primary)' }}>{detailProgress.overallPct}%</strong>
              </div>
              <div className="m3-subsurface">
                <span className="muted" style={{ fontSize: '0.78rem' }}>{strings.avgQuizScoreLabel}</span>
                <strong style={{ fontSize: '1.1rem' }}>
                  {detailProgress.avgQuizScore !== null ? `${detailProgress.avgQuizScore}%` : '—'}
                </strong>
              </div>
              <div className="m3-subsurface">
                <span className="muted" style={{ fontSize: '0.78rem' }}>{strings.progressAssignmentsLabel}</span>
                <strong style={{ fontSize: '1.1rem' }}>
                  {detailProgress.completedAssignments} / {detailProgress.totalAssignments}
                </strong>
              </div>
              <div className="m3-subsurface">
                <span className="muted" style={{ fontSize: '0.78rem' }}>{strings.progressLecturesLabel}</span>
                <strong style={{ fontSize: '1.1rem' }}>
                  {detailProgress.followedLectures} / {detailProgress.totalLectures}
                </strong>
              </div>
              <div className="m3-subsurface">
                <span className="muted" style={{ fontSize: '0.78rem' }}>{strings.attendanceRateLabel}</span>
                <strong style={{ fontSize: '1.1rem', color: 'var(--gold)' }}>
                  {detailProgress.totalQrSessions > 0
                    ? `${detailProgress.qrAttendancePct}% (${detailProgress.attendedQrSessions}/${detailProgress.totalQrSessions})`
                    : '—'}
                </strong>
              </div>
            </div>

            {/* Quiz History */}
            <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px' }}>
              <ClipboardCheck size={16} style={{ color: 'var(--primary)' }} />
              <span>{strings.studentQuizHistoryTitle}</span>
            </div>
            {detailProgress.studentAttempts.length === 0 ? (
              <div className="muted" style={{ fontSize: '0.85rem' }}>{strings.noAttemptsYet}</div>
            ) : (
              detailProgress.studentAttempts.map((att) => (
                <div key={att.id} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }}>
                  <div>
                    <div style={{ fontWeight: 700 }}>{att.quizTitle}</div>
                    <div className="muted" style={{ fontSize: '0.8rem' }}>{att.status}</div>
                  </div>
                  <span className="pill pill-secondary">
                    {att.graded ? `${att.score}%` : strings.statusOpen}
                  </span>
                </div>
              ))
            )}

            {/* Assignments Status & Scores */}
            <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px', marginTop: '4px' }}>
              <CheckCircle2 size={16} style={{ color: 'var(--secondary)' }} />
              <span>{strings.studentAssignmentsStatusTitle}</span>
            </div>
            {detailProgress.scopedAssignments.length === 0 ? (
              <div className="muted" style={{ fontSize: '0.85rem' }}>{strings.noAssignmentsTitle}</div>
            ) : (
              detailProgress.scopedAssignments.map((a) => {
                const sub = detailProgress.studentSubmissions.find((s) => s.assignmentId === a.id);
                const done = (selectedStudent.completedAssignmentIds || []).includes(a.id) || Boolean(sub);
                const overdue = !done && Number(a.dueAtMillis) > 0 && Number(a.dueAtMillis) < Date.now();
                const isGraded = sub?.status === 'GRADED' && typeof sub?.score === 'number';
                return (
                  <div key={a.id} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap' }}>
                    <div>
                      <div style={{ fontWeight: 600 }}>{a.title}</div>
                      {a.courseTitle ? <div className="muted" style={{ fontSize: '0.78rem' }}>{a.courseTitle}</div> : null}
                    </div>
                    <div className="row-gap">
                      {isGraded ? (
                        <span className="pill pill-secondary">
                          {sub.score} / {sub.maxPoints || a.maxPoints || 100}
                        </span>
                      ) : sub ? (
                        <span className="pill pill-primary">{strings.submittedWorkBadge}</span>
                      ) : null}
                      <span className={`pill ${done ? 'pill-secondary' : overdue ? 'pill-error' : 'pill-tertiary'}`}>
                        {done ? strings.completedBadge : overdue ? strings.overdueBadge : strings.upcomingBadge}
                      </span>
                    </div>
                  </div>
                );
              })
            )}

            {/* Live Lectures Attendance */}
            <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px', marginTop: '4px' }}>
              <Video size={16} style={{ color: 'var(--primary)' }} />
              <span>{strings.studentLecturesAttendanceTitle} ({detailProgress.attendedLiveLectures}/{detailProgress.totalLiveLectures})</span>
            </div>
            {detailProgress.scopedLectures.length === 0 ? (
              <div className="muted" style={{ fontSize: '0.85rem' }}>{strings.noLecturesTitle}</div>
            ) : (
              detailProgress.scopedLectures.map((lec) => {
                const attended = detailProgress.studentAttendances.some((att) => att.lectureId === lec.id);
                return (
                  <div key={lec.id} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                      <div style={{ fontWeight: 600 }}>{lec.title}</div>
                      <div className="muted" style={{ fontSize: '0.78rem' }}>{lec.courseName}</div>
                    </div>
                    <span className={`pill ${attended ? 'pill-secondary' : 'pill-error'}`}>
                      {attended ? strings.attendedBadge : strings.notAttendedBadge}
                    </span>
                  </div>
                );
              })
            )}

            {/* QR Attendance Sessions */}
            <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px', marginTop: '4px' }}>
              <QrCode size={16} style={{ color: 'var(--gold)' }} />
              <span>{strings.qrAttendanceHistoryTitle} ({detailProgress.attendedQrSessions}/{detailProgress.totalQrSessions})</span>
            </div>
            {detailProgress.scopedAttendanceSessions.length === 0 ? (
              <div className="muted" style={{ fontSize: '0.85rem' }}>{strings.noAttendanceSessionsYet}</div>
            ) : (
              detailProgress.scopedAttendanceSessions.map((sess) => {
                const rec = detailProgress.studentQrRecords.find((r) => r.sessionId === sess.id);
                const statusBadge = rec
                  ? rec.status === 'LATE'
                    ? strings.statusLate
                    : rec.status === 'EXCUSED'
                      ? strings.statusExcused
                      : strings.statusPresent
                  : strings.notAttendedBadge;
                return (
                  <div key={sess.id} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                      <div style={{ fontWeight: 600 }}>{sess.courseName}</div>
                      <div className="muted" style={{ fontSize: '0.78rem' }}>{sess.sessionDateKey}</div>
                    </div>
                    <span className={`pill ${rec ? 'pill-secondary' : 'pill-error'}`}>
                      {statusBadge}
                    </span>
                  </div>
                );
              })
            )}

            {/* Lectures Followed */}
            <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px', marginTop: '4px' }}>
              <BookOpenCheck size={16} style={{ color: 'var(--tertiary)' }} />
              <span>{strings.studentLecturesStatusTitle}</span>
            </div>
            {detailProgress.scopedCourses.length === 0 ? (
              <div className="muted" style={{ fontSize: '0.85rem' }}>{strings.noCoursesTitle}</div>
            ) : (
              detailProgress.scopedCourses.map((c) => {
                const watched = (selectedStudent.watchedLectureIds || []).includes(c.id);
                return (
                  <div key={c.id} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span style={{ fontWeight: 600 }}>{c.title}</span>
                    <span className={`pill ${watched ? 'pill-secondary' : 'pill-primary'}`}>
                      {watched ? strings.lectureWatchedBadge : strings.markLectureWatchedAction}
                    </span>
                  </div>
                );
              })
            )}
          </div>
        </div>
      ) : null}
    </div>
  );
}
