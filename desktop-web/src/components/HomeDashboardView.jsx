import React, { useEffect, useMemo, useState } from 'react';
import {
  Award,
  BookOpen,
  CalendarDays,
  CheckCircle2,
  ChevronRight,
  MessageSquare,
  QrCode,
  School,
  Sparkles,
  Users,
  Video
} from 'lucide-react';
import { currentRoundId, formatCountdown, loadFunState, nextRefreshMillis, targetQuestionCount } from '../data/funTrivia';
import { matchesStudentScope } from '../data/firestoreService';
import { computeStudentProgress } from '../data/progressCalculator';
import { GoldStopwatchSvg } from './UniCoreLogo';

function formatInitials(name = '') {
  const parts = String(name || 'U').trim().split(/\s+/);
  if (parts.length >= 2) return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  return String(name || 'U').slice(0, 2).toUpperCase();
}

function formatScheduledTime(ms) {
  if (!ms || !Number.isFinite(ms)) return '';
  try {
    return new Date(ms).toLocaleString([], {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
  } catch {
    return '';
  }
}

export default function HomeDashboardView({
  strings,
  language,
  userRole,
  userProfile,
  systemSettings = null,
  courses = [],
  assignments = [],
  submissions = [],
  quizzes = [],
  attempts = [],
  scheduleItems = [],
  scheduleTimetableBundles = [],
  lectures = [],
  lectureAttendances = [],
  attendanceSessions = [],
  attendanceRecords = [],
  onJoinLecture,
  onOpenQrScanner,
  onNavigateTab
}) {
  const isArabic = language !== 'ENGLISH';
  const [nowMs, setNowMs] = useState(() => Date.now());
  const funState = useMemo(() => loadFunState(), [nowMs]);

  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(id);
  }, []);

  const showAttendance = systemSettings?.showAttendanceInProgress !== false;
  const progress = useMemo(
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
        progressAttendanceWeight: systemSettings?.progressAttendanceWeight ?? 25,
        nowMs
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
      systemSettings?.progressAttendanceWeight,
      nowMs
    ]
  );

  // Combined lecture schedule: embedded live lectures first, then published schedule items, then recent courses
  const lectureEntries = useMemo(() => {
    const items = [];
    lectures
      .filter((l) => l.status !== 'ended' && matchesStudentScope(userProfile, userRole, {
        departmentId: l.departmentId,
        departmentName: l.departmentName,
        academicYear: l.academicYear || l.year,
        sectionName: l.sectionName || l.section
      }))
      .forEach((l) => {
        const isLive = l.status === 'live';
        const timeStr = formatScheduledTime(Number(l.scheduledAt));
        items.push({
          id: `lec-${l.id}`,
          title: l.title,
          courseAndDoctor: [l.courseName, l.doctorName].filter(Boolean).join(' • '),
          timeLabel: timeStr,
          isLive,
          sortOrder: isLive ? 0 : 1,
          onClick: () => {
            if (isLive && onJoinLecture) {
              onJoinLecture(l);
            } else {
              onNavigateTab('CAMPUS');
            }
          }
        });
      });

    scheduleItems
      .filter((s) => matchesStudentScope(userProfile, userRole, s))
      .forEach((s) => {
        items.push({
          id: `sched-${s.id}`,
          title: s.title,
          courseAndDoctor: [s.instructorName, s.locationOrMode].filter(Boolean).join(' • '),
          timeLabel: s.startTimeText || '',
          isLive: false,
          sortOrder: 2,
          onClick: () => onNavigateTab('CAMPUS')
        });
      });

    if (items.length < 4 && Array.isArray(scheduleTimetableBundles) && scheduleTimetableBundles.length > 0) {
      const todayDow = (new Date().getDay() + 1) % 7;
      const dayLabels = isArabic
        ? ['السبت', 'الأحد', 'الإثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة']
        : ['Sat', 'Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri'];
      const slotPool = scheduleTimetableBundles
        .filter((tt) => matchesStudentScope(userProfile, userRole, {
          departmentId: tt.departmentId,
          departmentName: tt.departmentName,
          academicYear: tt.academicYear,
          sectionName: tt.sectionScope
        }))
        .flatMap((tt) =>
          (tt.entries || [])
            .filter((slot) => matchesStudentScope(userProfile, userRole, {
              departmentId: tt.departmentId,
              departmentName: slot.departmentName || tt.departmentName,
              academicYear: slot.academicYear || tt.academicYear,
              sectionName: slot.sectionScope
            }))
            .map((slot, idx) => ({
              ...slot,
              __idx: idx,
              __sortKey: ((Number(slot.dayOfWeek) - todayDow + 7) % 7) * 1000 + (Number(slot.orderIndex) || idx)
            }))
        )
        .sort((a, b) => a.__sortKey - b.__sortKey);

      slotPool.slice(0, 4 - items.length).forEach((slot) => {
        const dayStr = dayLabels[Number(slot.dayOfWeek)] || slot.dayName || '';
        items.push({
          id: `tt-${slot.dayOfWeek}-${slot.__idx}`,
          title: slot.subject,
          courseAndDoctor: [
            slot.roomOrLab && slot.roomOrLab !== '-' ? slot.roomOrLab : null,
            slot.instructorName && slot.instructorName !== '-' ? slot.instructorName : null,
            slot.sectionScope
          ].filter(Boolean).join(' • '),
          timeLabel: [dayStr, slot.startTimeText].filter(Boolean).join(' • '),
          isLive: false,
          sortOrder: 3,
          onClick: () => onNavigateTab('CAMPUS')
        });
      });
    }

    if (items.length < 4) {
      courses
        .filter((c) => matchesStudentScope(userProfile, userRole, c))
        .slice(0, 4 - items.length)
        .forEach((c) => {
          items.push({
            id: `course-${c.id}`,
            title: c.title,
            courseAndDoctor: [c.departmentName, c.authorName].filter(Boolean).join(' • ') || strings.navCourses,
            timeLabel: c.academicYear && c.academicYear !== 'ALL' ? c.academicYear : '',
            isLive: false,
            sortOrder: 4,
            onClick: () => onNavigateTab('COURSES')
          });
        });
    }

    return items.sort((a, b) => a.sortOrder - b.sortOrder).slice(0, 4);
  }, [lectures, scheduleItems, scheduleTimetableBundles, courses, userProfile, userRole, isArabic, strings, onJoinLecture, onNavigateTab]);

  const roundId = currentRoundId(nowMs);
  const countdownText = formatCountdown(Math.max(0, nextRefreshMillis(roundId) - nowMs));
  const roundQuestionCount = targetQuestionCount(funState.roundsCompleted || 0);

  // SVG Circular Progress Math
  const radius = 42;
  const circumference = 2 * Math.PI * radius;
  const strokeDashoffset = circumference * (1 - Math.max(0, Math.min(100, progress.overallPct)) / 100);

  const quickHubItems = [
    ...(userRole === 'STUDENT' && onOpenQrScanner
      ? [{ id: 'QR_SCAN', label: strings.scanAttendanceQrAction, icon: QrCode, onClick: onOpenQrScanner }]
      : []),
    { id: 'COURSES', label: strings.navCourses, icon: School },
    { id: 'DUE', label: strings.navDue, icon: CalendarDays },
    { id: 'AI_TUTOR', label: strings.navTutor, icon: Sparkles },
    { id: 'CHAT', label: strings.navChat, icon: MessageSquare },
    { id: 'CAMPUS', label: strings.navCampus, icon: Video },
    ...(userRole !== 'STUDENT' ? [{ id: 'STUDENTS', label: strings.navStudents, icon: Users }] : [])
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {/* 1. Full-Width Progress Dashboard Hero Card (clean circular ring, no sparkline) */}
      <div
        className="violet-glow-card"
        style={{ cursor: 'pointer' }}
        onClick={() => onNavigateTab('COURSES')}
      >
        <div className="hero-progress-full">
          <div style={{ position: 'relative', width: '104px', height: '104px', flexShrink: 0 }}>
            <svg width="104" height="104" viewBox="0 0 104 104">
              <defs>
                <linearGradient id="hero-ring-grad" x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stopColor="#FDE047" />
                  <stop offset="50%" stopColor="#F59E0B" />
                  <stop offset="100%" stopColor="#FB923C" />
                </linearGradient>
              </defs>
              <circle
                cx="52"
                cy="52"
                r={radius}
                fill="none"
                stroke="rgba(255,255,255,0.12)"
                strokeWidth="9.5"
              />
              <circle
                cx="52"
                cy="52"
                r={radius}
                fill="none"
                stroke="url(#hero-ring-grad)"
                strokeWidth="9.5"
                strokeLinecap="round"
                strokeDasharray={circumference}
                strokeDashoffset={strokeDashoffset}
                transform="rotate(-90 52 52)"
              />
            </svg>
            <div
              style={{
                position: 'absolute',
                inset: 0,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                fontSize: '1.38rem',
                fontWeight: 900,
                color: '#FDE047'
              }}
            >
              {progress.overallPct}%
            </div>
          </div>

          <div style={{ flex: 1, minWidth: '200px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
            <div>
              <div style={{ fontWeight: 800, fontSize: '1.12rem', color: '#FFFFFF' }}>
                {strings.progressCardTitle}
              </div>
              <div style={{ fontSize: '0.82rem', color: 'rgba(255,255,255,0.76)', marginTop: '2px' }}>
                {strings.progressDashboardSub}
              </div>
            </div>

            <div className="stats-3-grid" style={{ gap: '8px' }}>
              <div className="m3-subsurface" style={{ padding: '7px 8px', alignItems: 'center', background: 'rgba(255,255,255,0.07)', borderColor: 'rgba(245,158,11,0.18)' }}>
                <span style={{ fontWeight: 800, fontSize: '0.92rem', color: '#FDE047' }}>
                  {progress.followedLectures}/{progress.totalLectures}
                </span>
                <span style={{ fontSize: '0.72rem', color: 'rgba(255,255,255,0.74)', whiteSpace: 'nowrap' }}>
                  {strings.lecturesStatLabel}
                </span>
              </div>
              <div className="m3-subsurface" style={{ padding: '7px 8px', alignItems: 'center', background: 'rgba(255,255,255,0.07)', borderColor: 'rgba(245,158,11,0.18)' }}>
                <span style={{ fontWeight: 800, fontSize: '0.92rem', color: '#FDE047' }}>
                  {progress.avgQuizScore !== null ? `${progress.avgQuizScore}%` : '—'}
                </span>
                <span style={{ fontSize: '0.72rem', color: 'rgba(255,255,255,0.74)', whiteSpace: 'nowrap' }}>
                  {strings.avgQuizScoreLabel}
                </span>
              </div>
              <div className="m3-subsurface" style={{ padding: '7px 8px', alignItems: 'center', background: 'rgba(255,255,255,0.07)', borderColor: 'rgba(245,158,11,0.18)' }}>
                <span style={{ fontWeight: 800, fontSize: '0.92rem', color: '#FDE047' }}>
                  {showAttendance && progress.totalQrSessions > 0
                    ? `${progress.qrAttendancePct}%`
                    : progress.overdueAssignments}
                </span>
                <span style={{ fontSize: '0.72rem', color: 'rgba(255,255,255,0.74)', whiteSpace: 'nowrap' }}>
                  {showAttendance && progress.totalQrSessions > 0
                    ? strings.attendanceRateLabel
                    : strings.overdueAssignmentsCountLabel}
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* 2. Balanced 3-Stat Grid: Quizzes, Assignments, Lectures */}
      <div className="stats-3-grid">
        <button type="button" className="stat-tile-card" onClick={() => onNavigateTab('CHALLENGES')}>
          <span
            className="stat-tile-icon"
            style={{ background: 'rgba(245, 158, 11, 0.14)', border: '1px solid rgba(245, 158, 11, 0.28)', color: 'var(--amber)' }}
          >
            <Award size={18} />
          </span>
          <div style={{ fontWeight: 900, fontSize: '1.3rem', color: 'var(--amber)' }}>
            {progress.solvedQuizzes}
          </div>
          <div style={{ fontWeight: 600, fontSize: '0.8rem', color: 'var(--text-secondary)', lineHeight: 1.3 }}>
            {strings.completedQuizzesLabel}
          </div>
        </button>

        <button type="button" className="stat-tile-card" onClick={() => onNavigateTab('DUE')}>
          <span
            className="stat-tile-icon"
            style={{ background: 'rgba(251, 146, 60, 0.14)', border: '1px solid rgba(251, 146, 60, 0.28)', color: 'var(--orange)' }}
          >
            <CheckCircle2 size={18} />
          </span>
          <div style={{ fontWeight: 900, fontSize: '1.3rem', color: 'var(--orange)' }}>
            {progress.completedAssignments}
          </div>
          <div style={{ fontWeight: 600, fontSize: '0.8rem', color: 'var(--text-secondary)', lineHeight: 1.3 }}>
            {strings.assignmentsLabel}
          </div>
        </button>

        <button type="button" className="stat-tile-card" onClick={() => onNavigateTab('CAMPUS')}>
          <span
            className="stat-tile-icon"
            style={{ background: 'rgba(167, 139, 250, 0.14)', border: '1px solid rgba(167, 139, 250, 0.28)', color: 'var(--tertiary)' }}
          >
            <Video size={18} />
          </span>
          <div style={{ fontWeight: 900, fontSize: '1.3rem', color: 'var(--tertiary)' }}>
            {progress.followedLectures}/{progress.totalLectures}
          </div>
          <div style={{ fontWeight: 600, fontSize: '0.8rem', color: 'var(--text-secondary)', lineHeight: 1.3 }}>
            {strings.lecturesStatLabel}
          </div>
        </button>
      </div>

      {/* 3. Lecture Schedule Sleek Cards */}
      <div className="glow-card" style={{ gap: '12px' }}>
        <div className="row-between">
          <div style={{ fontWeight: 800, fontSize: '1.05rem' }}>{strings.lectureScheduleTitle}</div>
          <button
            type="button"
            className="btn btn-text"
            style={{ minHeight: '34px', padding: '4px 8px', fontSize: '0.84rem' }}
            onClick={() => onNavigateTab('CAMPUS')}
          >
            <span>{strings.viewAllLabel}</span>
            <ChevronRight size={15} />
          </button>
        </div>

        {lectureEntries.length === 0 ? (
          <div className="m3-subsurface" style={{ alignItems: 'center', padding: '20px', textAlign: 'center' }}>
            <BookOpen size={28} style={{ color: 'var(--gold)' }} />
            <div className="muted">{strings.noScheduleTitle}</div>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            {lectureEntries.map((item) => (
              <div key={item.id} className="lecture-row-card" onClick={item.onClick}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '12px', minWidth: 0, flex: 1 }}>
                  <div
                    style={{
                      width: '40px',
                      height: '40px',
                      borderRadius: '12px',
                      background: 'linear-gradient(135deg, #24194A, #1A1F38)',
                      border: '1px solid rgba(245, 158, 11, 0.30)',
                      color: '#FDE047',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      fontWeight: 800,
                      fontSize: '0.82rem',
                      flexShrink: 0
                    }}
                  >
                    {formatInitials(item.courseAndDoctor || item.title)}
                  </div>
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <div
                      style={{
                        fontWeight: 700,
                        fontSize: '0.94rem',
                        whiteSpace: 'nowrap',
                        overflow: 'hidden',
                        textOverflow: 'ellipsis'
                      }}
                    >
                      {item.title}
                    </div>
                    {item.courseAndDoctor ? (
                      <div
                        className="muted"
                        style={{
                          fontSize: '0.79rem',
                          whiteSpace: 'nowrap',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis'
                        }}
                      >
                        {item.courseAndDoctor}
                      </div>
                    ) : null}
                    {item.timeLabel ? (
                      <div style={{ fontSize: '0.74rem', color: 'var(--gold)', fontWeight: 600, marginTop: '2px' }}>
                        {item.timeLabel}
                      </div>
                    ) : null}
                  </div>
                </div>

                {item.isLive ? (
                  <span className="live-pill">
                    <span className="live-dot" />
                    <span>{strings.livePillLabel}</span>
                  </span>
                ) : (
                  <span
                    className="pill pill-primary"
                    style={{ fontSize: '0.74rem', border: '1px solid rgba(245, 158, 11, 0.25)', whiteSpace: 'nowrap' }}
                  >
                    {strings.lectureStatusScheduled}
                  </span>
                )}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* 4. Compact Challenge Mode 12h Card */}
      <div
        className="challenge-card"
        onClick={() => onNavigateTab('CHALLENGES')}
        role="button"
        tabIndex={0}
        onKeyDown={(e) => {
          if (e.key === 'Enter' || e.key === ' ') onNavigateTab('CHALLENGES');
        }}
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
          <div style={{ fontWeight: 800, fontSize: '1.02rem', color: '#FFFFFF' }}>
            {strings.challengeModeTitle}
          </div>
          <div
            style={{
              fontSize: '1.78rem',
              fontWeight: 900,
              letterSpacing: '0.03em',
              color: '#FDE047',
              lineHeight: 1.15
            }}
          >
            {countdownText}
          </div>
          <div style={{ fontSize: '0.76rem', color: 'rgba(255, 255, 255, 0.78)', fontWeight: 600 }}>
            {isArabic
              ? `جولة متجددة كل 12 ساعة • ${roundQuestionCount} أسئلة • ${funState.totalXp || 0} XP • ${funState.streakCount || 0} 🔥`
              : `12h Cycle • ${roundQuestionCount} Questions • ${funState.totalXp || 0} XP • ${funState.streakCount || 0} 🔥`}
          </div>
        </div>
        <GoldStopwatchSvg size={54} />
      </div>

      {/* 5. Quick-Hub Row */}
      <div className="quick-hub-row">
        {quickHubItems.map((hub) => {
          const HubIcon = hub.icon;
          return (
            <button
              key={hub.id}
              type="button"
              className="quick-hub-chip"
              onClick={() => (hub.onClick ? hub.onClick() : onNavigateTab(hub.id))}
            >
              <HubIcon size={16} style={{ color: 'var(--gold)' }} />
              <span>{hub.label}</span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
