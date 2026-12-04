import React, { useState } from 'react';
import { ClipboardCheck, Flame } from 'lucide-react';
import { ForFunZone } from './CampusHubView';
import QuizzesView from './QuizzesView';

export default function ChallengesView({
  strings,
  language,
  db,
  auth,
  userRole,
  userProfile,
  systemSettings,
  departments = [],
  courses = [],
  quizzes = [],
  attempts = [],
  pomodoroState,
  onStartPomodoro,
  onPausePomodoro,
  onResetPomodoro,
  onQuizActiveChange,
  onShowToast
}) {
  const [subTab, setSubTab] = useState('CHALLENGE_12H');
  const isArabic = language !== 'ENGLISH';

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
      <div className="violet-glow-card">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div>
            <h2 style={{ margin: 0, color: '#FFFFFF' }}>{strings.navChallenges}</h2>
            <div style={{ color: 'rgba(255,255,255,0.75)', fontSize: '0.86rem', marginTop: '4px' }}>
              {strings.forFunTitle} • {strings.quizzesTitle}
            </div>
          </div>
          <div className="chip-row">
            <button
              type="button"
              className={`m3-chip ${subTab === 'CHALLENGE_12H' ? 'selected' : ''}`}
              onClick={() => {
                setSubTab('CHALLENGE_12H');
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
          </div>
        </div>
      </div>

      {subTab === 'CHALLENGE_12H' ? (
        <ForFunZone
          strings={strings}
          isArabic={isArabic}
          userRole={userRole}
          systemSettings={systemSettings}
          pomodoroState={pomodoroState}
          onStartPomodoro={onStartPomodoro}
          onPausePomodoro={onPausePomodoro}
          onResetPomodoro={onResetPomodoro}
          onShowToast={onShowToast}
        />
      ) : (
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
          onQuizActiveChange={onQuizActiveChange}
          onShowToast={onShowToast}
        />
      )}
    </div>
  );
}
