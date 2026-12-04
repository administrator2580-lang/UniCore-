import React, { useMemo } from 'react';
import { AlertTriangle, BookOpenCheck, CheckCircle2, ClipboardCheck, QrCode, TrendingUp } from 'lucide-react';
import { computeStudentProgress } from '../data/progressCalculator';

export default function StudentProgressCard({
  strings,
  userProfile,
  systemSettings = null,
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
  const showAttendance = systemSettings?.showAttendanceInProgress !== false;
  const summary = useMemo(
    () =>
      computeStudentProgress({
        studentProfile: userProfile,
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
        progressAttendanceWeight: systemSettings?.progressAttendanceWeight ?? 25
      }),
    [
      userProfile,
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
      systemSettings?.progressAttendanceWeight
    ]
  );

  return (
    <div className="m3-card accent-secondary" style={{ gap: '12px' }}>
      <div className="row-between" style={{ flexWrap: 'wrap' }}>
        <div className="row-gap">
          <div className="pill pill-primary" style={{ padding: '8px', borderRadius: '12px' }}>
            <TrendingUp size={20} />
          </div>
          <div>
            <div style={{ fontWeight: 800, fontSize: '1.05rem' }}>{strings.progressDashboardTitle}</div>
            <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.progressDashboardSub}</div>
          </div>
        </div>
        <span
          className={`pill ${summary.overallPct >= 75 ? 'pill-secondary' : summary.overallPct >= 45 ? 'pill-primary' : 'pill-tertiary'}`}
          style={{ fontWeight: 800, fontSize: '0.98rem', padding: '6px 12px' }}
        >
          {summary.overallPct}%
        </span>
      </div>

      <div className="m3-progress-track">
        <div
          className="m3-progress-fill"
          style={{
            width: `${summary.overallPct}%`,
            background: summary.overallPct >= 75 ? 'var(--secondary)' : 'var(--primary)'
          }}
        />
      </div>

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))',
          gap: '10px'
        }}
      >
        <div className="m3-subsurface" style={{ background: 'var(--surface)', gap: '4px' }}>
          <div className="row-gap" style={{ color: 'var(--primary)', fontWeight: 700, fontSize: '0.82rem' }}>
            <ClipboardCheck size={15} />
            <span>{strings.progressQuizzesLabel}</span>
          </div>
          <div style={{ fontWeight: 800, fontSize: '1.15rem' }}>
            {summary.solvedQuizzes} / {summary.totalQuizzes}
          </div>
        </div>

        <div className="m3-subsurface" style={{ background: 'var(--surface)', gap: '4px' }}>
          <div className="row-gap" style={{ color: 'var(--secondary)', fontWeight: 700, fontSize: '0.82rem' }}>
            <CheckCircle2 size={15} />
            <span>{strings.progressAssignmentsLabel}</span>
          </div>
          <div style={{ fontWeight: 800, fontSize: '1.15rem' }}>
            {summary.completedAssignments} / {summary.totalAssignments}
          </div>
        </div>

        <div className="m3-subsurface" style={{ background: 'var(--surface)', gap: '4px' }}>
          <div className="row-gap" style={{ color: 'var(--tertiary)', fontWeight: 700, fontSize: '0.82rem' }}>
            <BookOpenCheck size={15} />
            <span>{strings.progressLecturesLabel}</span>
          </div>
          <div style={{ fontWeight: 800, fontSize: '1.15rem' }}>
            {summary.followedLectures} / {summary.totalLectures}
          </div>
        </div>

        {showAttendance && summary.totalQrSessions > 0 ? (
          <div className="m3-subsurface" style={{ background: 'var(--surface)', gap: '4px' }}>
            <div className="row-gap" style={{ color: 'var(--gold)', fontWeight: 700, fontSize: '0.82rem' }}>
              <QrCode size={15} />
              <span>{strings.attendanceRateLabel}</span>
            </div>
            <div style={{ fontWeight: 800, fontSize: '1.15rem' }}>
              {summary.qrAttendancePct}% ({summary.attendedQrSessions}/{summary.totalQrSessions})
            </div>
          </div>
        ) : null}
      </div>

      {summary.overdueAssignments > 0 || summary.avgQuizScore !== null || summary.avgAssignmentPct !== null ? (
        <div className="chip-row">
          {summary.overdueAssignments > 0 ? (
            <span className="pill pill-error">
              <AlertTriangle size={13} />
              <span>
                {strings.overdueAssignmentsCountLabel}: {summary.overdueAssignments}
              </span>
            </span>
          ) : null}
          {summary.avgQuizScore !== null ? (
            <span className="pill pill-secondary">
              {strings.avgQuizScoreLabel}: {summary.avgQuizScore}%
            </span>
          ) : null}
          {summary.avgAssignmentPct !== null ? (
            <span className="pill pill-primary">
              {strings.assignmentsLabel}: {summary.avgAssignmentPct}%
            </span>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
