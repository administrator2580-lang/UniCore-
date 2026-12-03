import React, { useEffect, useMemo, useState } from 'react';
import {
  BookOpen,
  CalendarDays,
  ChevronRight,
  FolderKanban,
  MessageSquare,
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

export default function HomeDashboardView({
  strings,
  language,
  userRole,
  userProfile,
  courses = [],
  assignments = [],
  submissions = [],
  quizzes = [],
  attempts = [],
  scheduleItems = [],
  lectures = [],
  lectureAttendances = [],
  onJoinLecture,
  onNavigateTab
}) {
  const isArabic = language !== 'ENGLISH';
  const [nowMs, setNowMs] = useState(() => Date.now());
  const funState = useMemo(() => loadFunState(), [nowMs]);

  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(id);
  }, []);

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
        nowMs
      }),
    [userProfile, courses, assignments, submissions, quizzes, attempts, lectures, lectureAttendances, nowMs]
  );

  // Build trend points from graded quiz scores + overall percentage
  const trendPoints = useMemo(() => {
    const scores = (progress.studentAttempts || [])
      .filter((a) => a.graded)
      .slice(-5)
      .map((a) => Math.max(0.15, Math.min(1, (Number(a.score) || 0) / 100)));
    if (scores.length >= 2) return scores;
    const base = Math.max(0.2, Math.min(0.95, progress.overallPct / 100 || 0.25));
    return [base * 0.45, base * 0.72, base * 0.62, base];
  }, [progress.studentAttempts, progress.overallPct]);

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
        items.push({
          id: `lec-${l.id}`,
          title: l.title,
          speaker: [l.courseName, l.doctorName].filter(Boolean).join(' • '),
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
          speaker: [s.instructorName || s.locationOrMode, s.startTimeText].filter(Boolean).join(' • '),
          isLive: false,
          sortOrder: 2,
          onClick: () => onNavigateTab('CAMPUS')
        });
      });

    if (items.length < 4) {
      courses
        .filter((c) => matchesStudentScope(userProfile, userRole, c))
        .slice(0, 4)
        .forEach((c) => {
          items.push({
            id: `course-${c.id}`,
            title: c.title,
            speaker: c.authorName || c.departmentName || strings.navCourses,
            isLive: false,
            sortOrder: 3,
            onClick: () => onNavigateTab('COURSES')
          });
        });
    }

    return items.sort((a, b) => a.sortOrder - b.sortOrder).slice(0, 4);
  }, [lectures, scheduleItems, courses, userProfile, userRole, strings, onJoinLecture, onNavigateTab]);

  const roundId = currentRoundId(nowMs);
  const countdownText = formatCountdown(Math.max(0, nextRefreshMillis(roundId) - nowMs));
  const roundQuestionCount = targetQuestionCount(funState.roundsCompleted || 0);

  // SVG Circular Progress Math
  const radius = 40;
  const circumference = 2 * Math.PI * radius;
  const strokeDashoffset = circumference * (1 - Math.max(0, Math.min(100, progress.overallPct)) / 100);

  // Sparkline coordinates
  const sparkCoords = trendPoints.map((v, idx) => {
    const x = 8 + (idx / Math.max(1, trendPoints.length - 1)) * 78;
    const y = 42 - Math.max(0, Math.min(1, v)) * 32;
    return { x, y };
  });
  const sparkPath = sparkCoords.map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x} ${p.y}`).join(' ');

  const quickHubItems = [
    { id: 'DUE', label: strings.navDue, icon: CalendarDays },
    { id: 'AI_TUTOR', label: strings.navTutor, icon: Sparkles },
    { id: 'CHAT', label: strings.navChat, icon: MessageSquare },
    { id: 'CAMPUS', label: strings.navCampus, icon: Video },
    { id: 'VAULT', label: strings.navFiles, icon: FolderKanban },
    ...(userRole !== 'STUDENT' ? [{ id: 'STUDENTS', label: strings.navStudents, icon: Users }] : [])
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
      {/* Hero Split Progress Card + Stacked Counter Cards (Matching 57955.jpg) */}
      <div className="hero-dashboard-grid">
        <div
          className="violet-glow-card"
          style={{ cursor: 'pointer', justifyContent: 'space-between' }}
          onClick={() => onNavigateTab('COURSES')}
        >
          <div>
            <div style={{ fontWeight: 800, fontSize: '1.04rem', color: '#FFFFFF' }}>
              {strings.progressCardTitle}
            </div>
            <div style={{ fontSize: '0.76rem', color: 'rgba(255,255,255,0.72)', marginTop: '2px' }}>
              {strings.progressLecturesLabel}: {progress.followedLectures}/{progress.totalLectures}
            </div>
          </div>

          <div className="row-between" style={{ alignItems: 'center', marginTop: '4px' }}>
            <div style={{ position: 'relative', width: '98px', height: '98px', flexShrink: 0 }}>
              <svg width="98" height="98" viewBox="0 0 98 98">
                <defs>
                  <linearGradient id="hero-ring-grad" x1="0%" y1="0%" x2="100%" y2="100%">
                    <stop offset="0%" stopColor="#FDE047" />
                    <stop offset="50%" stopColor="#F59E0B" />
                    <stop offset="100%" stopColor="#FB923C" />
                  </linearGradient>
                </defs>
                <circle
                  cx="49"
                  cy="49"
                  r={radius}
                  fill="none"
                  stroke="rgba(255,255,255,0.14)"
                  strokeWidth="9.5"
                />
                <circle
                  cx="49"
                  cy="49"
                  r={radius}
                  fill="none"
                  stroke="url(#hero-ring-grad)"
                  strokeWidth="9.5"
                  strokeLinecap="round"
                  strokeDasharray={circumference}
                  strokeDashoffset={strokeDashoffset}
                  transform="rotate(-90 49 49)"
                  style={{ filter: 'drop-shadow(0 0 6px rgba(251, 146, 60, 0.55))' }}
                />
              </svg>
              <div
                style={{
                  position: 'absolute',
                  inset: 0,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  fontSize: '1.28rem',
                  fontWeight: 900,
                  color: '#FB923C'
                }}
              >
                {progress.overallPct}%
              </div>
            </div>

            <svg width="94" height="50" viewBox="0 0 94 50" aria-hidden="true">
              <path
                d={sparkPath}
                fill="none"
                stroke="#FB923C"
                strokeWidth="2.4"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
              {sparkCoords.map((pt, i) => (
                <circle key={i} cx={pt.x} cy={pt.y} r="3.2" fill="#FB923C" stroke="#2A1952" strokeWidth="1.4" />
              ))}
            </svg>
          </div>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          <button
            type="button"
            className="glow-card"
            style={{
              textAlign: 'start',
              cursor: 'pointer',
              flex: 1,
              justifyContent: 'center',
              color: 'var(--text-primary)'
            }}
            onClick={() => onNavigateTab('CHALLENGES')}
          >
            <div style={{ fontWeight: 700, fontSize: '0.94rem', lineHeight: 1.3 }}>
              {strings.completedQuizzesLabel}
            </div>
            <div style={{ fontWeight: 900, fontSize: '1.35rem', color: 'var(--orange)' }}>
              ({progress.solvedQuizzes})
            </div>
          </button>

          <button
            type="button"
            className="glow-card"
            style={{
              textAlign: 'start',
              cursor: 'pointer',
              flex: 1,
              justifyContent: 'center',
              color: 'var(--text-primary)'
            }}
            onClick={() => onNavigateTab('DUE')}
          >
            <div style={{ fontWeight: 700, fontSize: '0.94rem', lineHeight: 1.3 }}>
              {strings.assignmentsLabel}
            </div>
            <div style={{ fontWeight: 900, fontSize: '1.35rem', color: 'var(--orange)' }}>
              ({progress.completedAssignments})
            </div>
          </button>
        </div>
      </div>

      {/* Lecture Schedule Card (57955.jpg) */}
      <div className="glow-card" style={{ gap: '14px' }}>
        <div className="row-between">
          <div style={{ fontWeight: 800, fontSize: '1.08rem' }}>{strings.lectureScheduleTitle}</div>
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
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {lectureEntries.map((item) => (
              <div
                key={item.id}
                onClick={item.onClick}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: '12px',
                  cursor: 'pointer',
                  padding: '4px 2px'
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '12px', minWidth: 0 }}>
                  <div
                    style={{
                      width: '42px',
                      height: '42px',
                      borderRadius: '50%',
                      background: 'linear-gradient(135deg, #2A1952, #3A2073)',
                      border: '1px solid rgba(245, 158, 11, 0.45)',
                      color: '#FDE047',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      fontWeight: 800,
                      fontSize: '0.86rem',
                      flexShrink: 0
                    }}
                  >
                    {formatInitials(item.speaker)}
                  </div>
                  <div style={{ minWidth: 0 }}>
                    <div
                      style={{
                        fontWeight: 700,
                        fontSize: '0.96rem',
                        whiteSpace: 'nowrap',
                        overflow: 'hidden',
                        textOverflow: 'ellipsis'
                      }}
                    >
                      {item.title}
                    </div>
                    <div
                      className="muted"
                      style={{
                        fontSize: '0.8rem',
                        whiteSpace: 'nowrap',
                        overflow: 'hidden',
                        textOverflow: 'ellipsis'
                      }}
                    >
                      {item.speaker}
                    </div>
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
                    style={{ fontSize: '0.74rem', border: '1px solid rgba(245, 158, 11, 0.35)' }}
                  >
                    {strings.upcomingBadge}
                  </span>
                )}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Challenge Mode 12h Countdown Card (57955.jpg) */}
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
          <div style={{ fontWeight: 800, fontSize: '1.08rem', color: '#FFFFFF' }}>
            {strings.challengeModeTitle}
          </div>
          <div
            style={{
              fontSize: '2rem',
              fontWeight: 900,
              letterSpacing: '0.03em',
              color: '#FFFFFF',
              lineHeight: 1.1
            }}
          >
            {countdownText}
          </div>
          <div style={{ fontSize: '0.78rem', color: 'rgba(253, 224, 71, 0.9)', fontWeight: 600 }}>
            {isArabic
              ? `جولة متجددة كل 12 ساعة • ${roundQuestionCount} أسئلة • ${funState.totalXp || 0} XP`
              : `12h Cycle • ${roundQuestionCount} Questions • ${funState.totalXp || 0} XP`}
          </div>
        </div>
        <GoldStopwatchSvg size={64} />
      </div>

      {/* Quick-Hub Row for Secondary Destinations */}
      <div className="quick-hub-row">
        {quickHubItems.map((hub) => {
          const HubIcon = hub.icon;
          return (
            <button
              key={hub.id}
              type="button"
              className="quick-hub-chip"
              onClick={() => onNavigateTab(hub.id)}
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
