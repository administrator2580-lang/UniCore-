import React, { useMemo, useState } from 'react';
import {
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Crown,
  Flame,
  Library,
  Plus,
  Sparkles,
  Trash2,
  Trophy,
  X
} from 'lucide-react';
import { generateCurriculumChallengeQuestions } from '../data/aiTutorService';
import {
  bulkCreateChallengeQuestions,
  createChallengeQuestion,
  deleteChallengeQuestion,
  incrementDailyCounter,
  matchesDoctorScope
} from '../data/firestoreService';
import { filterAndRankLeaderboard, loadFunState } from '../data/funTrivia';
import {
  buildCandidateList,
  findBestMatches,
  loadMatchedMaterialsForAi,
  SOURCE_AUTO
} from '../data/studyMaterialMatcher';
import { safeUserErrorMessage } from '../security/validators';
import { sectionsMatch } from '../utils/arabicNormalize';

export function ChallengeLeaderboardPanel({
  strings,
  currentUserId,
  userRole = 'STUDENT',
  userProfile = null,
  leaderboardEntries = [],
  departments = []
}) {
  const [scope, setScope] = useState('SECTION'); // SECTION | YEAR | ALL
  const [expanded, setExpanded] = useState(false);
  const [staffDeptId, setStaffDeptId] = useState('');
  const [staffYear, setStaffYear] = useState('');

  const localFun = useMemo(() => loadFunState(), [leaderboardEntries]);

  const ranked = useMemo(
    () =>
      filterAndRankLeaderboard({
        entries: leaderboardEntries,
        userProfile,
        userRole,
        scope,
        sectionsMatch,
        staffDepartmentId: staffDeptId || null,
        staffAcademicYear: staffYear || null
      }),
    [leaderboardEntries, userProfile, userRole, scope, staffDeptId, staffYear]
  );

  const myRow = useMemo(
    () => ranked.find((r) => r.entry.userId === currentUserId) || null,
    [ranked, currentUserId]
  );

  const visibleRows = expanded ? ranked : ranked.slice(0, 5);
  const selectedDeptObj = departments.find((d) => d.id === staffDeptId) || null;
  const availableYears = selectedDeptObj?.years?.length
    ? selectedDeptObj.years
    : ['Year 1', 'Year 2', 'Year 3', 'Year 4'];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
      <div className="m3-card" style={{ gap: '10px' }}>
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <Trophy size={18} style={{ color: 'var(--amber)' }} />
            <span style={{ fontWeight: 800, fontSize: '1.02rem' }}>{strings.leaderboardTabTitle}</span>
          </div>
          <div className="chip-row">
            <button
              type="button"
              className={`m3-chip ${scope === 'SECTION' ? 'selected' : ''}`}
              onClick={() => setScope('SECTION')}
            >
              <span>{strings.leaderboardSectionScope}</span>
            </button>
            <button
              type="button"
              className={`m3-chip ${scope === 'YEAR' ? 'selected' : ''}`}
              onClick={() => setScope('YEAR')}
            >
              <span>{strings.leaderboardYearScope}</span>
            </button>
            {userRole !== 'STUDENT' ? (
              <button
                type="button"
                className={`m3-chip ${scope === 'ALL' ? 'selected' : ''}`}
                onClick={() => setScope('ALL')}
              >
                <span>{strings.leaderboardAllScope}</span>
              </button>
            ) : null}
          </div>
        </div>

        {userRole !== 'STUDENT' && departments.length > 0 ? (
          <div className="row-gap" style={{ flexWrap: 'wrap' }}>
            <select
              className="m3-input"
              style={{ flex: '1 1 180px' }}
              value={staffDeptId}
              onChange={(e) => {
                setStaffDeptId(e.target.value);
                setStaffYear('');
              }}
            >
              <option value="">{strings.allDepartmentsChip || 'All Departments'}</option>
              {departments.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.name}
                </option>
              ))}
            </select>
            <select
              className="m3-input"
              style={{ flex: '1 1 140px' }}
              value={staffYear}
              onChange={(e) => setStaffYear(e.target.value)}
            >
              <option value="">{strings.allLabel || 'All Years'}</option>
              {availableYears.map((y) => (
                <option key={y} value={y}>
                  {y}
                </option>
              ))}
            </select>
          </div>
        ) : null}
      </div>

      {userRole === 'STUDENT' ? (
        <div className="m3-card leaderboard-my-rank">
          <div className="row-between" style={{ flexWrap: 'wrap' }}>
            <div>
              <div className="muted" style={{ fontSize: '0.78rem', fontWeight: 700 }}>
                {strings.myRankTitle}
              </div>
              <div style={{ fontWeight: 900, fontSize: '1.15rem', color: '#FDE047', marginTop: '2px' }}>
                {myRow ? `#${myRow.rank} • ${myRow.entry.displayName}` : userProfile?.name || 'Student'}
              </div>
              <div className="muted" style={{ fontSize: '0.78rem', marginTop: '2px' }}>
                {[userProfile?.academicYear, userProfile?.sectionName].filter(Boolean).join(' • ')}
              </div>
            </div>
            <div className="chip-row">
              <span className="pill pill-primary">
                {myRow ? myRow.entry.totalXp : localFun.totalXp || 0} XP
              </span>
              <span className="pill pill-tertiary">
                <Flame size={13} />
                <span>{myRow ? myRow.entry.streakCount : localFun.streakCount || 0}</span>
              </span>
            </div>
          </div>
        </div>
      ) : null}

      <div className="m3-card" style={{ gap: '8px' }}>
        {ranked.length === 0 ? (
          <div className="m3-subsurface" style={{ textAlign: 'center', padding: '22px' }}>
            <Trophy size={28} style={{ color: 'var(--amber)', margin: '0 auto' }} />
            <div className="muted">{strings.leaderboardEmpty}</div>
          </div>
        ) : (
          <>
            {visibleRows.map(({ entry, rank }) => {
              const isMe = entry.userId === currentUserId;
              const rankCls = rank <= 3 ? `rank-${rank}` : '';
              const badgeCls = rank <= 3 ? `rank-badge-${rank}` : '';
              return (
                <div
                  key={entry.userId}
                  className={`leaderboard-row ${rankCls} ${isMe ? 'is-me' : ''}`}
                >
                  <div className="row-gap" style={{ minWidth: 0, flex: 1 }}>
                    <span className={`rank-badge ${badgeCls}`}>
                      {rank === 1 ? <Crown size={15} /> : `#${rank}`}
                    </span>
                    <div style={{ minWidth: 0 }}>
                      <div
                        style={{
                          fontWeight: 800,
                          fontSize: '0.94rem',
                          whiteSpace: 'nowrap',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis'
                        }}
                      >
                        {entry.displayName}
                      </div>
                      <div className="muted" style={{ fontSize: '0.76rem' }}>
                        {[entry.departmentName, entry.academicYear, entry.sectionName]
                          .filter(Boolean)
                          .join(' • ')}
                      </div>
                    </div>
                  </div>
                  <div className="chip-row" style={{ flexShrink: 0 }}>
                    <span className="pill pill-primary" style={{ fontSize: '0.78rem' }}>
                      {entry.totalXp} XP
                    </span>
                    <span className="pill pill-tertiary" style={{ fontSize: '0.78rem' }}>
                      <Flame size={12} />
                      <span>{entry.streakCount}</span>
                    </span>
                  </div>
                </div>
              );
            })}

            {ranked.length > 5 ? (
              <button
                type="button"
                className="btn btn-outlined"
                style={{ alignSelf: 'center', marginTop: '4px' }}
                onClick={() => setExpanded((v) => !v)}
              >
                {expanded ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
                <span>{expanded ? strings.showLessRankings : strings.showMoreRankings}</span>
              </button>
            ) : null}
          </>
        )}
      </div>
    </div>
  );
}

export function QuestionBankModal({
  strings,
  language,
  clients,
  db,
  auth,
  userRole,
  userProfile,
  courses = [],
  driveFiles = [],
  challengeQuestions = [],
  onClose,
  onShowToast
}) {
  const manageableCourses = useMemo(() => {
    if (userRole === 'SUPER_ADMIN') return courses;
    if (userRole === 'DOCTOR') {
      return courses.filter((c) => matchesDoctorScope(userProfile, c));
    }
    return [];
  }, [courses, userRole, userProfile]);

  const [selectedCourseId, setSelectedCourseId] = useState(manageableCourses[0]?.id || '');
  const [mode, setMode] = useState('MANUAL'); // MANUAL | AI
  const [busy, setBusy] = useState(false);

  // Manual form
  const [qText, setQText] = useState('');
  const [opt1, setOpt1] = useState('');
  const [opt2, setOpt2] = useState('');
  const [opt3, setOpt3] = useState('');
  const [opt4, setOpt4] = useState('');
  const [correctIdx, setCorrectIdx] = useState(0);
  const [explanation, setExplanation] = useState('');

  // AI drafts
  const [aiCount, setAiCount] = useState(4);
  const [aiDrafts, setAiDrafts] = useState([]);

  const selectedCourse =
    manageableCourses.find((c) => c.id === selectedCourseId) || manageableCourses[0] || null;

  const courseQuestions = useMemo(
    () =>
      selectedCourse
        ? challengeQuestions.filter((q) => q.courseId === selectedCourse.id)
        : [],
    [challengeQuestions, selectedCourse]
  );

  const handleSaveManual = async (e) => {
    e.preventDefault();
    if (!selectedCourse) return;
    const opts = [opt1, opt2, opt3, opt4].map((o) => o.trim()).filter(Boolean);
    if (opts.length < 2) {
      onShowToast('Please provide at least 2 answer options.');
      return;
    }
    setBusy(true);
    try {
      await createChallengeQuestion(db, auth, {
        course: selectedCourse,
        question: qText,
        options: opts,
        correctIdx: Math.min(correctIdx, opts.length - 1),
        explanation: explanation.trim() || opts[Math.min(correctIdx, opts.length - 1)],
        sourceType: 'MANUAL'
      });
      setQText('');
      setOpt1('');
      setOpt2('');
      setOpt3('');
      setOpt4('');
      setCorrectIdx(0);
      setExplanation('');
      onShowToast(strings.saveQuestionAction);
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Failed to save question.'));
    } finally {
      setBusy(false);
    }
  };

  const handleGenerateAi = async () => {
    if (!selectedCourse || !clients?.app) return;
    setBusy(true);
    try {
      const candidates = buildCandidateList(courses, driveFiles, []);
      const courseCand = candidates.filter((c) => c.sourceId === `course_${selectedCourse.id}`);
      const relatedDrive = findBestMatches(
        selectedCourse.title,
        candidates.filter((c) => c.kind === 'DRIVE'),
        SOURCE_AUTO,
        1
      );
      const materials = await loadMatchedMaterialsForAi({
        db,
        matchedCandidates: [...courseCand, ...relatedDrive].slice(0, 2)
      });
      const drafts = await generateCurriculumChallengeQuestions({
        app: clients.app,
        config: clients.config,
        courseTitle: selectedCourse.title,
        courseDescription: selectedCourse.description || '',
        materials,
        count: aiCount,
        language
      });
      setAiDrafts(drafts);
      if (auth.currentUser?.uid) {
        incrementDailyCounter(db, auth.currentUser.uid, true).catch(() => {});
      }
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not generate AI questions.'));
    } finally {
      setBusy(false);
    }
  };

  const handleSaveAiDrafts = async () => {
    if (!selectedCourse || aiDrafts.length === 0) return;
    setBusy(true);
    try {
      const saved = await bulkCreateChallengeQuestions(db, auth, {
        course: selectedCourse,
        drafts: aiDrafts
      });
      setAiDrafts([]);
      onShowToast(`${strings.saveGeneratedQuestionsAction} (${saved})`);
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not save generated questions.'));
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteSaved = async (q) => {
    setBusy(true);
    try {
      await deleteChallengeQuestion(db, auth, q.id);
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Could not delete question.'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-panel question-bank-modal"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="row-between">
          <div className="row-gap">
            <Library size={19} style={{ color: 'var(--amber)' }} />
            <h3 style={{ margin: 0 }}>{strings.questionBankTitle}</h3>
          </div>
          <button type="button" className="icon-btn" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        {manageableCourses.length === 0 ? (
          <div className="m3-subsurface" style={{ textAlign: 'center', padding: '20px' }}>
            <div className="muted">No scoped courses assigned to manage questions.</div>
          </div>
        ) : (
          <>
            <div className="field-group">
              <label className="field-label">{strings.selectCourseLabel}</label>
              <select
                className="m3-input"
                value={selectedCourse?.id || ''}
                onChange={(e) => {
                  setSelectedCourseId(e.target.value);
                  setAiDrafts([]);
                }}
              >
                {manageableCourses.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.title} {c.academicYear ? `(${c.academicYear})` : ''}
                  </option>
                ))}
              </select>
            </div>

            <div className="chip-row">
              <button
                type="button"
                className={`m3-chip ${mode === 'MANUAL' ? 'selected' : ''}`}
                onClick={() => setMode('MANUAL')}
              >
                <Plus size={14} />
                <span>{strings.addManualQuestionTab}</span>
              </button>
              <button
                type="button"
                className={`m3-chip ${mode === 'AI' ? 'selected' : ''}`}
                onClick={() => setMode('AI')}
              >
                <Sparkles size={14} />
                <span>{strings.generateAiQuestionsTab}</span>
              </button>
            </div>

            {mode === 'MANUAL' ? (
              <form onSubmit={handleSaveManual} style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <div className="field-group">
                  <label className="field-label">{strings.questionPromptInputLabel}</label>
                  <textarea
                    className="m3-input"
                    rows={2}
                    maxLength={400}
                    value={qText}
                    onChange={(e) => setQText(e.target.value)}
                    required
                  />
                </div>
                <div className="field-label">{strings.optionsLabel}</div>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '8px' }}>
                  <input
                    className="m3-input"
                    placeholder="Option 1 *"
                    maxLength={180}
                    value={opt1}
                    onChange={(e) => setOpt1(e.target.value)}
                    required
                  />
                  <input
                    className="m3-input"
                    placeholder="Option 2 *"
                    maxLength={180}
                    value={opt2}
                    onChange={(e) => setOpt2(e.target.value)}
                    required
                  />
                  <input
                    className="m3-input"
                    placeholder="Option 3"
                    maxLength={180}
                    value={opt3}
                    onChange={(e) => setOpt3(e.target.value)}
                  />
                  <input
                    className="m3-input"
                    placeholder="Option 4"
                    maxLength={180}
                    value={opt4}
                    onChange={(e) => setOpt4(e.target.value)}
                  />
                </div>
                <div className="row-gap" style={{ flexWrap: 'wrap' }}>
                  <div className="field-group" style={{ minWidth: '150px' }}>
                    <label className="field-label">{strings.correctOptionLabel}</label>
                    <select
                      className="m3-input"
                      value={correctIdx}
                      onChange={(e) => setCorrectIdx(Number(e.target.value))}
                    >
                      {[opt1, opt2, opt3, opt4]
                        .map((o, i) => ({ o: o.trim(), i }))
                        .filter((x) => x.o || x.i < 2)
                        .map((x) => (
                          <option key={x.i} value={x.i}>
                            #{x.i + 1} {x.o ? `— ${x.o.slice(0, 28)}` : ''}
                          </option>
                        ))}
                    </select>
                  </div>
                  <div className="field-group" style={{ flex: 2 }}>
                    <label className="field-label">{strings.explanationInputLabel}</label>
                    <input
                      className="m3-input"
                      maxLength={400}
                      value={explanation}
                      onChange={(e) => setExplanation(e.target.value)}
                      required
                    />
                  </div>
                </div>
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  <Plus size={15} />
                  <span>{strings.saveQuestionAction}</span>
                </button>
              </form>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <div className="row-between" style={{ flexWrap: 'wrap' }}>
                  <div className="chip-row">
                    <span className="field-label">{strings.questionCountLabel}:</span>
                    {[3, 4, 5, 6].map((cnt) => (
                      <button
                        key={cnt}
                        type="button"
                        className={`m3-chip ${aiCount === cnt ? 'selected' : ''}`}
                        onClick={() => setAiCount(cnt)}
                      >
                        <span>{cnt}</span>
                      </button>
                    ))}
                  </div>
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={busy}
                    onClick={handleGenerateAi}
                  >
                    <Sparkles size={15} />
                    <span>{busy ? strings.generatingQuestionsText : strings.generateFromCourseBtn}</span>
                  </button>
                </div>

                {aiDrafts.length > 0 ? (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                    <div className="row-between">
                      <span className="field-label">{strings.aiDraftsPreviewTitle} ({aiDrafts.length})</span>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={busy}
                        onClick={handleSaveAiDrafts}
                      >
                        <CheckCircle2 size={15} />
                        <span>{strings.saveGeneratedQuestionsAction}</span>
                      </button>
                    </div>
                    {aiDrafts.map((d, idx) => (
                      <div key={idx} className="m3-subsurface" style={{ gap: '6px' }}>
                        <div className="row-between">
                          <span style={{ fontWeight: 700, fontSize: '0.92rem' }}>
                            {idx + 1}. {d.question}
                          </span>
                          <button
                            type="button"
                            className="icon-btn"
                            onClick={() => setAiDrafts((prev) => prev.filter((_, i) => i !== idx))}
                          >
                            <Trash2 size={15} />
                          </button>
                        </div>
                        <div className="muted" style={{ fontSize: '0.8rem' }}>
                          {d.options.map((o, oi) => (
                            <div key={oi} style={{ color: oi === d.correctIdx ? 'var(--secondary)' : undefined, fontWeight: oi === d.correctIdx ? 700 : 400 }}>
                              {oi === d.correctIdx ? '✓ ' : '• '}
                              {o}
                            </div>
                          ))}
                        </div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--amber)' }}>
                          {strings.questionExplanationLabel}: {d.explanation}
                        </div>
                      </div>
                    ))}
                  </div>
                ) : null}
              </div>
            )}

            <hr style={{ borderColor: 'var(--outline-soft)', width: '100%' }} />

            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              <div className="field-label">
                {strings.savedBankQuestionsTitle} ({courseQuestions.length})
              </div>
              {courseQuestions.length === 0 ? (
                <div className="muted" style={{ fontSize: '0.84rem' }}>
                  {strings.noCurriculumQuestionsBankYet}
                </div>
              ) : (
                courseQuestions.map((q) => (
                  <div key={q.id} className="m3-subsurface row-between" style={{ gap: '10px' }}>
                    <div style={{ minWidth: 0, flex: 1 }}>
                      <div style={{ fontWeight: 700, fontSize: '0.88rem' }}>{q.question}</div>
                      <div className="muted" style={{ fontSize: '0.76rem', marginTop: '2px' }}>
                        ✓ {q.options?.[q.correctIdx] || ''} • {q.explanation}
                      </div>
                    </div>
                    <button
                      type="button"
                      className="icon-btn"
                      disabled={busy}
                      onClick={() => handleDeleteSaved(q)}
                      title={strings.deleteAction || 'Delete'}
                    >
                      <Trash2 size={15} style={{ color: 'var(--error)' }} />
                    </button>
                  </div>
                ))
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
}
