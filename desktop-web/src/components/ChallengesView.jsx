import React, { useState } from 'react';
import {
  ClipboardCheck,
  Clock,
  Flame,
  Library,
  Pause,
  Play,
  RotateCcw,
  Trophy
} from 'lucide-react';
import { ForFunZone } from './CampusHubView';
import { ChallengeLeaderboardPanel, QuestionBankModal } from './ChallengeLeaderboardAndBank';
import QuizzesView from './QuizzesView';

export default function ChallengesView({
  strings,
  language,
  clients,
  db,
  auth,
  userRole,
  userProfile,
  systemSettings,
  departments = [],
  courses = [],
  driveFiles = [],
  quizzes = [],
  attempts = [],
  challengeQuestions = [],
  leaderboardEntries = [],
  pomodoroState,
  onStartPomodoro,
  onPausePomodoro,
  onResetPomodoro,
  onSwitchPomodoroPhase,
  onFunProgressUpdated,
  onQuizActiveChange,
  onShowToast
}) {
  const [subTab, setSubTab] = useState('CHALLENGE_12H'); // CHALLENGE_12H | QUIZZES | LEADERBOARD
  const [isTakingQuiz, setIsTakingQuiz] = useState(false);
  const [showQuestionBank, setShowQuestionBank] = useState(false);
  const isArabic = language !== 'ENGLISH';
  const canManageQuestionBank = userRole === 'SUPER_ADMIN' || userRole === 'DOCTOR';
  const currentUserId = auth?.currentUser?.uid || userProfile?.userId || '';

  const effectiveFocus = pomodoroState?.phase !== 'BREAK';
  const effectiveRunning = Boolean(pomodoroState?.running);
  const secLeft = Math.max(0, Number(pomodoroState?.remainingSeconds) || 0);
  const mins = String(Math.floor(secLeft / 60)).padStart(2, '0');
  const secs = String(secLeft % 60).padStart(2, '0');

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {!isTakingQuiz ? (
        <div className="violet-glow-card compact-challenges-header">
          <div className="row-between" style={{ flexWrap: 'wrap', gap: '10px' }}>
            <h2 style={{ margin: 0, color: '#FFFFFF', fontSize: '1.22rem' }}>
              {strings.navChallenges}
            </h2>

            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              <div className="inline-pomodoro-pill" title={strings.pomodoroSwitchPhaseHint}>
                <Clock size={14} style={{ color: 'var(--amber)' }} />
                <button
                  type="button"
                  className="inline-pomodoro-phase-btn"
                  onClick={() => onSwitchPomodoroPhase?.(!effectiveFocus)}
                  title={strings.pomodoroSwitchPhaseHint}
                >
                  {effectiveFocus ? strings.pomodoroFocusPhase : strings.pomodoroBreakPhase}
                </button>
                <span className="inline-pomodoro-clock">
                  {mins}:{secs}
                </span>
                <button
                  type="button"
                  className="inline-pomodoro-icon-btn"
                  onClick={() => {
                    if (effectiveRunning) onPausePomodoro?.();
                    else onStartPomodoro?.();
                  }}
                  title={effectiveRunning ? strings.pauseTimerAction : strings.startTimerAction}
                >
                  {effectiveRunning ? <Pause size={13} /> : <Play size={13} />}
                </button>
                <button
                  type="button"
                  className="inline-pomodoro-icon-btn"
                  onClick={() => onResetPomodoro?.()}
                  title={strings.resetTimerAction}
                >
                  <RotateCcw size={13} />
                </button>
              </div>

              {canManageQuestionBank ? (
                <button
                  type="button"
                  className="m3-chip selected"
                  style={{ minHeight: '34px' }}
                  onClick={() => setShowQuestionBank(true)}
                >
                  <Library size={14} />
                  <span>{strings.manageQuestionBankAction}</span>
                </button>
              ) : null}
            </div>
          </div>

          <div className="chip-scroll">
            <button
              type="button"
              className={`m3-chip ${subTab === 'CHALLENGE_12H' ? 'selected' : ''}`}
              onClick={() => {
                setSubTab('CHALLENGE_12H');
                setIsTakingQuiz(false);
                onQuizActiveChange?.(false);
              }}
            >
              <Flame size={15} />
              <span>{strings.challengeModeTitle}</span>
            </button>
            <button
              type="button"
              className={`m3-chip ${subTab === 'QUIZZES' ? 'selected' : ''}`}
              onClick={() => setSubTab('QUIZZES')}
            >
              <ClipboardCheck size={15} />
              <span>{strings.navQuizzes}</span>
            </button>
            <button
              type="button"
              className={`m3-chip ${subTab === 'LEADERBOARD' ? 'selected' : ''}`}
              onClick={() => {
                setSubTab('LEADERBOARD');
                setIsTakingQuiz(false);
                onQuizActiveChange?.(false);
              }}
            >
              <Trophy size={15} />
              <span>{strings.leaderboardTabTitle}</span>
            </button>
          </div>
        </div>
      ) : null}

      {subTab === 'CHALLENGE_12H' ? (
        <ForFunZone
          strings={strings}
          isArabic={isArabic}
          userRole={userRole}
          userProfile={userProfile}
          courses={courses}
          challengeQuestions={challengeQuestions}
          systemSettings={systemSettings}
          pomodoroState={pomodoroState}
          onStartPomodoro={onStartPomodoro}
          onPausePomodoro={onPausePomodoro}
          onResetPomodoro={onResetPomodoro}
          showInlinePomodoro={false}
          onFunProgressUpdated={onFunProgressUpdated}
          onNavigateToLeaderboard={() => setSubTab('LEADERBOARD')}
          onShowToast={onShowToast}
        />
      ) : subTab === 'QUIZZES' ? (
        <QuizzesView
          strings={strings}
          db={db}
          auth={auth}
          userRole={userRole}
          userProfile={userProfile}
          departments={departments}
          courses={courses}
          quizzes={quizzes}
          attempts={attempts}
          onQuizActiveChange={(active) => {
            setIsTakingQuiz(active);
            onQuizActiveChange?.(active);
          }}
          onShowToast={onShowToast}
        />
      ) : (
        <ChallengeLeaderboardPanel
          strings={strings}
          currentUserId={currentUserId}
          userRole={userRole}
          userProfile={userProfile}
          leaderboardEntries={leaderboardEntries}
          departments={departments}
        />
      )}

      {showQuestionBank && canManageQuestionBank ? (
        <QuestionBankModal
          strings={strings}
          language={language}
          clients={clients}
          db={db}
          auth={auth}
          userRole={userRole}
          userProfile={userProfile}
          courses={courses}
          driveFiles={driveFiles}
          challengeQuestions={challengeQuestions}
          onClose={() => setShowQuestionBank(false)}
          onShowToast={onShowToast}
        />
      ) : null}
    </div>
  );
}
