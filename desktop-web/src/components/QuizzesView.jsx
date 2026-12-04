import React, { useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Calendar,
  CalendarClock,
  CheckCircle2,
  ClipboardCheck,
  Eye,
  Image as ImageIcon,
  Plus,
  RotateCcw,
  ShieldAlert,
  Trash2,
  X
} from 'lucide-react';
import {
  archiveMonthMeta,
  canManageAcademicItem,
  cancelQuizForViolation,
  createQuizWithAnswerKey,
  deleteQuiz,
  fetchQuizAnswerKeyForReview,
  gradeQuizAttemptAsAdmin,
  loadQuizImageDataUrl,
  matchesStudentScope,
  resetCancelledAttemptAsSuperAdmin,
  submitQuizAttempt
} from '../data/firestoreService';
import { safeUserErrorMessage } from '../security/validators';

const LETTERS = ['A', 'B', 'C', 'D', 'E', 'F'];

function formatDateTime(ms) {
  if (!ms) return '';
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

export default function QuizzesView({
  strings,
  db,
  auth,
  userRole,
  userProfile,
  departments = [],
  courses,
  quizzes,
  attempts,
  onQuizActiveChange,
  onShowToast
}) {
  const canManage = userRole !== 'STUDENT';
  const [activeQuiz, setActiveQuiz] = useState(null);
  const [showCreateQuiz, setShowCreateQuiz] = useState(false);
  const [violationBanner, setViolationBanner] = useState(null);
  const [selectedMonth, setSelectedMonth] = useState('ALL');
  const [reviewTarget, setReviewTarget] = useState(null); // { attempt, quiz, correctIndices }
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    onQuizActiveChange?.(Boolean(activeQuiz));
    return () => onQuizActiveChange?.(false);
  }, [activeQuiz, onQuizActiveChange]);

  const scopedCoursesForManage =
    userRole === 'DOCTOR'
      ? courses.filter((c) =>
          canManageAcademicItem(userProfile, userRole, {
            courseId: c.id,
            departmentId: c.departmentId,
            academicYear: c.academicYear
          })
        )
      : courses;

  const scopedQuizzes =
    userRole === 'ADMIN' || userRole === 'SUPER_ADMIN'
      ? quizzes
      : quizzes.filter((q) => matchesStudentScope(userProfile, userRole, q));

  const resolveMonthMeta = (item) => {
    if (item?.archiveMonthKey) {
      return {
        key: item.archiveMonthKey,
        label: item.archiveMonthLabel || item.archiveMonthKey
      };
    }
    const tsMs =
      Number(item?.startAtMillis) ||
      (item?.createdAt?.seconds ? item.createdAt.seconds * 1000 : 0) ||
      (item?.updatedAt?.seconds ? item.updatedAt.seconds * 1000 : 0);
    return tsMs > 0 ? archiveMonthMeta(tsMs) : null;
  };

  const availableMonths = React.useMemo(() => {
    const map = new Map();
    [...scopedQuizzes, ...attempts].forEach((item) => {
      const m = resolveMonthMeta(item);
      if (m?.key && !map.has(m.key)) map.set(m.key, m.label);
    });
    return Array.from(map.entries())
      .sort((a, b) => b[0].localeCompare(a[0]))
      .map(([key, label]) => ({ key, label }));
  }, [scopedQuizzes, attempts]);

  const monthFilteredQuizzes =
    selectedMonth === 'ALL'
      ? scopedQuizzes
      : scopedQuizzes.filter((q) => resolveMonthMeta(q)?.key === selectedMonth);

  const scopedQuizIds = new Set(scopedQuizzes.map((q) => q.id));
  const baseScopedAttempts =
    userRole === 'DOCTOR'
      ? attempts.filter((a) => scopedQuizIds.has(a.quizId))
      : attempts;
  const scopedAttempts =
    selectedMonth === 'ALL'
      ? baseScopedAttempts
      : baseScopedAttempts.filter((a) => {
          const attMonth = resolveMonthMeta(a)?.key;
          if (attMonth) return attMonth === selectedMonth;
          const q = quizzes.find((qz) => qz.id === a.quizId);
          return resolveMonthMeta(q)?.key === selectedMonth;
        });

  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 15_000);
    return () => clearInterval(id);
  }, []);

  const handleOpenReview = async (attempt, quizForAttempt) => {
    try {
      const keyDoc = await fetchQuizAnswerKeyForReview(db, attempt.quizId);
      setReviewTarget({
        attempt,
        quiz: quizForAttempt || { id: attempt.quizId, title: attempt.quizTitle, questionPrompts: [], optionBlocks: [] },
        correctIndices: keyDoc?.correctIndices || null
      });
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, strings.noQuizKeyFound));
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
      <div className="row-between" style={{ flexWrap: 'wrap' }}>
        <div>
          <h2 style={{ margin: 0 }}>{strings.quizzesTitle}</h2>
          <div className="muted">{strings.quizzesSubtitle}</div>
        </div>
        {canManage ? (
          <button
            type="button"
            className="btn btn-primary"
            disabled={scopedCoursesForManage.length === 0}
            onClick={() => setShowCreateQuiz(true)}
          >
            <Plus size={18} />
            <span>{strings.createQuizAction}</span>
          </button>
        ) : null}
      </div>

      {availableMonths.length > 0 ? (
        <div className="chip-scroll">
          <button
            type="button"
            className={`m3-chip ${selectedMonth === 'ALL' ? 'selected' : ''}`}
            onClick={() => setSelectedMonth('ALL')}
          >
            <Calendar size={14} />
            <span>{strings.allMonthsOption}</span>
          </button>
          {availableMonths.map((m) => (
            <button
              key={m.key}
              type="button"
              className={`m3-chip ${selectedMonth === m.key ? 'selected' : ''}`}
              onClick={() => setSelectedMonth(m.key)}
            >
              <span>{m.label}</span>
            </button>
          ))}
        </div>
      ) : null}

      {violationBanner ? (
        <div className="m3-card accent-error" style={{ color: 'var(--on-error-container)', gap: '8px' }}>
          <div className="row-between">
            <div className="row-gap" style={{ fontWeight: 800 }}>
              <ShieldAlert size={20} />
              <span>{violationBanner.title}</span>
            </div>
            <button type="button" className="icon-btn" onClick={() => setViolationBanner(null)}>
              <X size={16} />
            </button>
          </div>
          <div>{violationBanner.reason}</div>
        </div>
      ) : null}

      {monthFilteredQuizzes.length === 0 ? (
        <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '28px 18px' }}>
          <ClipboardCheck size={40} style={{ color: 'var(--primary)' }} />
          <div style={{ fontWeight: 700 }}>{strings.noQuizzesTitle}</div>
          <div className="muted">
            {userRole === 'STUDENT' ? strings.noQuizzesStudentSub : strings.noQuizzesAdminSub}
          </div>
        </div>
      ) : (
        monthFilteredQuizzes.map((quiz) => {
          const matchingAttempt = attempts.find((a) => a.quizId === quiz.id);
          const alreadyAttempted = Boolean(matchingAttempt);
          const isViolation = matchingAttempt?.status === 'CANCELLED_VIOLATION';
          const startMs = Number(quiz.startAtMillis || 0);
          const endMs = Number(quiz.endAtMillis || 0);
          const notStarted = !canManage && startMs > 0 && nowMs < startMs;
          const closed = !canManage && endMs > 0 && nowMs > endMs;

          let actionLabel = strings.takeQuizAction;
          if (isViolation) actionLabel = strings.quizViolationTitle;
          else if (alreadyAttempted) actionLabel = strings.submittedLocked;
          else if (notStarted) actionLabel = `${strings.quizNotStartedYet}: ${formatDateTime(startMs)}`;
          else if (closed) actionLabel = strings.quizEndedLabel;

          return (
            <div key={quiz.id} className="m3-card">
              <div className="row-between" style={{ flexWrap: 'wrap' }}>
                <h3 style={{ margin: 0 }}>{quiz.title}</h3>
                <div className="row-gap">
                  {quiz.hasImage ? (
                    <span className="pill pill-secondary">
                      <ImageIcon size={13} />
                    </span>
                  ) : null}
                  <span className="pill pill-primary">
                    {quiz.durationMinutes} {strings.minutesShort} • {(quiz.questionPrompts || []).length}Q
                  </span>
                  {canManageAcademicItem(userProfile, userRole, quiz) ? (
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ color: 'var(--error)' }}
                      onClick={() =>
                        deleteQuiz(db, quiz.id).catch((e) =>
                          onShowToast(safeUserErrorMessage(e, 'Could not delete quiz.'))
                        )
                      }
                      title={strings.deleteLabel}
                    >
                      <Trash2 size={16} />
                    </button>
                  ) : null}
                </div>
              </div>

              {(quiz.departmentName || (quiz.academicYear && quiz.academicYear !== 'ALL') || quiz.sectionName) ? (
                <div className="muted" style={{ fontSize: '0.8rem', fontWeight: 600 }}>
                  {[
                    quiz.departmentName,
                    quiz.academicYear && quiz.academicYear !== 'ALL' ? quiz.academicYear : null,
                    quiz.sectionName
                  ]
                    .filter(Boolean)
                    .join(' • ')}
                </div>
              ) : null}

              {(startMs > 0 || endMs > 0) ? (
                <div className="row-gap muted" style={{ fontSize: '0.82rem' }}>
                  <CalendarClock size={14} />
                  <span>
                    {startMs > 0 ? `${strings.quizStartLabel}: ${formatDateTime(startMs)}` : ''}
                    {startMs > 0 && endMs > 0 ? ' • ' : ''}
                    {endMs > 0 ? `${strings.quizEndLabel}: ${formatDateTime(endMs)}` : ''}
                  </span>
                </div>
              ) : null}

              <div className="muted">{quiz.questionPrompts?.[0] || ''}</div>

              {isViolation && matchingAttempt?.cancellationReason ? (
                <div className="pill pill-error" style={{ borderRadius: '10px', padding: '8px 12px', alignSelf: 'flex-start' }}>
                  <AlertTriangle size={15} />
                  <span>{matchingAttempt.cancellationReason}</span>
                </div>
              ) : null}

              <div>
                <button
                  type="button"
                  className={`btn ${isViolation ? 'btn-danger-outlined' : 'btn-primary'}`}
                  disabled={alreadyAttempted || notStarted || closed}
                  onClick={() => setActiveQuiz(quiz)}
                >
                  {actionLabel}
                </button>
              </div>
            </div>
          );
        })
      )}

      <h2 style={{ margin: '8px 0 0' }}>
        {userRole === 'STUDENT' ? strings.mySubmissionsTitle : strings.adminGradingTitle}
      </h2>

      {scopedAttempts.length === 0 ? (
        <div className="muted">{strings.noAttemptsYet}</div>
      ) : (
        scopedAttempts.map((attempt) => {
          const isViolation = attempt.status === 'CANCELLED_VIOLATION';
          const quizForAttempt = quizzes.find((q) => q.id === attempt.quizId);
          const canGradeThisAttempt =
            userRole === 'ADMIN' ||
            userRole === 'SUPER_ADMIN' ||
            (userRole === 'DOCTOR' && quizForAttempt && canManageAcademicItem(userProfile, userRole, quizForAttempt));
          return (
            <div key={attempt.id} className="m3-card">
              <div className="row-between" style={{ flexWrap: 'wrap' }}>
                <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                  <div style={{ fontWeight: 700, fontSize: '1.05rem' }}>{attempt.quizTitle}</div>
                  <div className="muted">
                    {attempt.studentName} • {attempt.status}
                  </div>
                  {isViolation && attempt.cancellationReason ? (
                    <div style={{ color: 'var(--error)', fontWeight: 600, fontSize: '0.86rem' }}>
                      {attempt.cancellationReason}
                    </div>
                  ) : null}
                  {attempt.graded && !isViolation ? (
                    <div className="row-gap" style={{ color: 'var(--secondary)', fontWeight: 700, fontSize: '0.88rem' }}>
                      <CheckCircle2 size={16} />
                      <span>
                        {strings.verifiedScoreLabel}: {attempt.score}%
                      </span>
                    </div>
                  ) : null}
                </div>
                <div className="row-gap" style={{ flexWrap: 'wrap' }}>
                  {canGradeThisAttempt ? (
                    <button
                      type="button"
                      className="btn btn-tonal"
                      onClick={() => handleOpenReview(attempt, quizForAttempt)}
                    >
                      <Eye size={14} />
                      <span>{strings.reviewAnswersAction}</span>
                    </button>
                  ) : null}
                  {canGradeThisAttempt && !attempt.graded ? (
                    <button
                      type="button"
                      className="btn btn-outlined"
                      onClick={async () => {
                        try {
                          const score = await gradeQuizAttemptAsAdmin(db, auth, attempt);
                          onShowToast(`${strings.verifiedScoreLabel}: ${score}%`);
                        } catch (err) {
                          onShowToast(safeUserErrorMessage(err, 'Could not grade quiz.'));
                        }
                      }}
                    >
                      {strings.autoGradeAction}
                    </button>
                  ) : null}
                  {userRole === 'SUPER_ADMIN' && isViolation ? (
                    <button
                      type="button"
                      className="btn btn-outlined"
                      onClick={async () => {
                        try {
                          await resetCancelledAttemptAsSuperAdmin(db, auth, attempt);
                          onShowToast(strings.resetAttemptAction);
                        } catch (err) {
                          onShowToast(safeUserErrorMessage(err, 'Could not reset attempt.'));
                        }
                      }}
                    >
                      <RotateCcw size={14} />
                      <span>{strings.resetAttemptAction}</span>
                    </button>
                  ) : null}
                </div>
              </div>
            </div>
          );
        })
      )}

      {activeQuiz ? (
        <TakeQuizModal
          strings={strings}
          db={db}
          quiz={activeQuiz}
          isStudent={userRole === 'STUDENT'}
          onClose={() => setActiveQuiz(null)}
          onSubmit={async (selectedIndices) => {
            try {
              await submitQuizAttempt(db, auth, { quiz: activeQuiz, selectedIndices });
              setActiveQuiz(null);
              onShowToast(strings.submittedLocked);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not submit quiz.'));
            }
          }}
          onViolation={async (selectedIndices, reason) => {
            const quizRef = activeQuiz;
            setActiveQuiz(null);
            setViolationBanner({
              title: `${strings.quizViolationTitle}: ${quizRef.title}`,
              reason
            });
            try {
              await cancelQuizForViolation(db, auth, {
                quiz: quizRef,
                selectedIndices,
                reason
              });
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not record quiz status.'));
            }
          }}
        />
      ) : null}

      {showCreateQuiz && scopedCoursesForManage.length > 0 ? (
        <CreateQuizModal
          strings={strings}
          courses={scopedCoursesForManage}
          departments={departments}
          onClose={() => setShowCreateQuiz(false)}
          onConfirm={async (payload) => {
            try {
              await createQuizWithAnswerKey(db, auth, payload);
              setShowCreateQuiz(false);
              onShowToast(strings.saveQuizAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not create quiz.'));
            }
          }}
        />
      ) : null}

      {reviewTarget ? (
        <ReviewAttemptAnswersModal
          strings={strings}
          attempt={reviewTarget.attempt}
          quiz={reviewTarget.quiz}
          correctIndices={reviewTarget.correctIndices}
          onClose={() => setReviewTarget(null)}
        />
      ) : null}
    </div>
  );
}

function ReviewAttemptAnswersModal({ strings, attempt, quiz, correctIndices, onClose }) {
  const prompts = quiz?.questionPrompts || [];
  const studentSelected = Array.isArray(attempt?.selectedIndices) ? attempt.selectedIndices : [];

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-panel"
        style={{ maxWidth: '680px', maxHeight: '88vh', overflowY: 'auto' }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="row-between">
          <div>
            <h3 style={{ margin: 0 }}>{strings.reviewAnswersAction}: {attempt.studentName}</h3>
            <div className="muted" style={{ fontSize: '0.82rem' }}>
              {attempt.quizTitle} {attempt.graded ? `• ${attempt.score}%` : ''}
            </div>
          </div>
          <button type="button" className="icon-btn" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        {!correctIndices ? (
          <div className="pill pill-tertiary" style={{ padding: '10px 12px', borderRadius: '10px' }}>
            {strings.noQuizKeyFound}
          </div>
        ) : null}

        {prompts.length === 0 ? (
          <div className="muted">{strings.noQuizKeyFound}</div>
        ) : (
          prompts.map((promptText, qIdx) => {
            const opts = String(quiz?.optionBlocks?.[qIdx] || '').split('|').filter(Boolean);
            const chosenIdx = Number(studentSelected[qIdx] ?? -1);
            const rightIdx = correctIndices ? Number(correctIndices[qIdx] ?? -1) : -1;
            const isRight = rightIdx >= 0 && chosenIdx === rightIdx;

            return (
              <div key={qIdx} className="m3-subsurface" style={{ gap: '8px' }}>
                <div className="row-between">
                  <span style={{ fontWeight: 700, color: 'var(--primary)', fontSize: '0.84rem' }}>
                    {strings.questionWord} {qIdx + 1}
                  </span>
                  {rightIdx >= 0 ? (
                    <span className={`pill ${isRight ? 'pill-secondary' : 'pill-error'}`}>
                      {isRight ? strings.correctAnswerLabel : strings.studentAnswerLabel}
                    </span>
                  ) : null}
                </div>
                <div style={{ fontWeight: 700 }}>{promptText}</div>
                <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                  {opts.map((opt, optIdx) => {
                    const isStudentChoice = optIdx === chosenIdx;
                    const isCorrectOpt = optIdx === rightIdx;
                    return (
                      <div
                        key={optIdx}
                        className="row-between"
                        style={{
                          padding: '8px 10px',
                          borderRadius: '10px',
                          border: `1px solid ${
                            isCorrectOpt
                              ? 'var(--secondary)'
                              : isStudentChoice
                                ? 'var(--error)'
                                : 'var(--outline-variant)'
                          }`,
                          background: isCorrectOpt
                            ? 'rgba(16, 185, 129, 0.14)'
                            : isStudentChoice
                              ? 'rgba(239, 68, 68, 0.12)'
                              : 'transparent',
                          fontSize: '0.88rem'
                        }}
                      >
                        <span>{LETTERS[optIdx] || optIdx + 1}. {opt}</span>
                        <div className="row-gap" style={{ gap: '6px' }}>
                          {isStudentChoice ? (
                            <span className="pill pill-primary" style={{ fontSize: '0.72rem' }}>
                              {strings.studentAnswerLabel}
                            </span>
                          ) : null}
                          {isCorrectOpt ? (
                            <span className="pill pill-secondary" style={{ fontSize: '0.72rem' }}>
                              <CheckCircle2 size={12} />
                              <span>{strings.correctAnswerLabel}</span>
                            </span>
                          ) : null}
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}

function TakeQuizModal({ strings, db, quiz, isStudent, onClose, onSubmit, onViolation }) {
  const prompts = quiz.questionPrompts || [];
  const total = Math.max(1, prompts.length);
  const [index, setIndex] = useState(0);
  const [selected, setSelected] = useState(() => Array(total).fill(0));
  const [quizImgUrl, setQuizImgUrl] = useState(null);
  const [zoomed, setZoomed] = useState(false);

  const selectedRef = useRef(selected);
  selectedRef.current = selected;
  const submittedOrCancelledRef = useRef(false);
  const onViolationRef = useRef(onViolation);
  onViolationRef.current = onViolation;
  const violationReasonRef = useRef(strings.quizViolationReasonDefault);
  violationReasonRef.current = strings.quizViolationReasonDefault;

  useEffect(() => {
    let active = true;
    if (quiz.hasImage) {
      loadQuizImageDataUrl(db, quiz)
        .then((url) => {
          if (active && url) setQuizImgUrl(url);
        })
        .catch(() => {});
    }
    return () => {
      active = false;
    };
  }, [db, quiz]);

  // Strict Anti-Cheat: Leaving app/tab/window immediately cancels active student quiz
  useEffect(() => {
    if (!isStudent) return undefined;
    let armed = false;
    const armTimer = setTimeout(() => {
      armed = true;
    }, 650);

    const triggerViolation = (reason) => {
      if (!armed || submittedOrCancelledRef.current) return;
      submittedOrCancelledRef.current = true;
      onViolationRef.current(selectedRef.current, reason);
    };

    const onVisibility = () => {
      if (document.hidden) {
        triggerViolation(violationReasonRef.current);
      }
    };
    const onBlur = () => {
      triggerViolation(violationReasonRef.current);
    };

    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('blur', onBlur);
    return () => {
      clearTimeout(armTimer);
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('blur', onBlur);
    };
  }, [isStudent, quiz.id]);

  const options = String(quiz.optionBlocks?.[index] || 'A|B').split('|');

  return (
    <div className="modal-backdrop">
      <div className="modal-panel" style={{ maxWidth: '640px' }} onClick={(e) => e.stopPropagation()}>
        <div>
          <h3 style={{ margin: 0 }}>{quiz.title}</h3>
          <div style={{ color: 'var(--primary)', fontWeight: 600, fontSize: '0.88rem' }}>
            {strings.questionWord} {index + 1} {strings.ofWord} {total}
          </div>
        </div>

        {isStudent ? (
          <div className="pill pill-tertiary" style={{ borderRadius: '10px', padding: '8px 12px', fontSize: '0.82rem' }}>
            <AlertTriangle size={15} />
            <span>{strings.quizAntiCheatNotice}</span>
          </div>
        ) : null}

        {quizImgUrl ? (
          <img
            src={quizImgUrl}
            alt={quiz.imageName || quiz.title}
            onClick={() => setZoomed(!zoomed)}
            style={{
              width: '100%',
              maxHeight: zoomed ? '420px' : '210px',
              objectFit: 'contain',
              borderRadius: '10px',
              background: 'var(--surface-variant)',
              cursor: 'pointer'
            }}
          />
        ) : null}

        <div style={{ fontSize: '1.05rem', fontWeight: 600 }}>{prompts[index] || ''}</div>
        <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
          {options.map((opt, idx) => (
            <label
              key={idx}
              className="m3-subsurface"
              style={{ flexDirection: 'row', alignItems: 'center', cursor: 'pointer' }}
            >
              <input
                type="radio"
                name={`q-${index}`}
                checked={selected[index] === idx}
                onChange={() => {
                  const next = [...selected];
                  next[index] = idx;
                  setSelected(next);
                }}
              />
              <span>{opt}</span>
            </label>
          ))}
        </div>
        <div className="row-between">
          {index > 0 ? (
            <button type="button" className="btn btn-text" onClick={() => setIndex(index - 1)}>
              {strings.prevQuestion}
            </button>
          ) : (
            <button
              type="button"
              className="btn btn-text"
              onClick={() => {
                submittedOrCancelledRef.current = true;
                onClose();
              }}
            >
              {strings.cancelAction}
            </button>
          )}
          {index < total - 1 ? (
            <button type="button" className="btn btn-primary" onClick={() => setIndex(index + 1)}>
              {strings.nextQuestion}
            </button>
          ) : (
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => {
                submittedOrCancelledRef.current = true;
                onSubmit(selected);
              }}
            >
              {strings.submitQuizAction}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}

function CreateQuizModal({ strings, courses, departments = [], onClose, onConfirm }) {
  const initialCourse = courses[0] || null;
  const [courseId, setCourseId] = useState(initialCourse?.id || '');
  const [deptId, setDeptId] = useState(initialCourse?.departmentId || '');
  const [academicYear, setAcademicYear] = useState(
    initialCourse?.academicYear && initialCourse.academicYear !== 'ALL' ? initialCourse.academicYear : ''
  );
  const [sectionName, setSectionName] = useState(initialCourse?.sectionName || '');
  const [title, setTitle] = useState('');
  const [durationMinutes, setDurationMinutes] = useState(15);
  const [startLocal, setStartLocal] = useState('');
  const [endLocal, setEndLocal] = useState('');
  const [imageFile, setImageFile] = useState(null);
  const [saving, setSaving] = useState(false);
  const [drafts, setDrafts] = useState([
    { prompt: '', options: ['', '', '', ''], correctIdx: 0 }
  ]);

  const chosenDept = departments.find((d) => d.id === deptId) || null;
  const selectedCourseObj = courses.find((c) => c.id === courseId) || null;

  const handleSelectCourse = (c) => {
    setCourseId(c.id);
    setDeptId(c.departmentId || '');
    setAcademicYear(c.academicYear && c.academicYear !== 'ALL' ? c.academicYear : '');
    setSectionName(c.sectionName || '');
  };

  const updateDraft = (idx, patch) => {
    setDrafts((prev) => prev.map((d, i) => (i === idx ? { ...d, ...patch } : d)));
  };

  const updateOption = (qIdx, optIdx, value) => {
    setDrafts((prev) =>
      prev.map((d, i) => {
        if (i !== qIdx) return d;
        const nextOpts = [...d.options];
        nextOpts[optIdx] = value;
        return { ...d, options: nextOpts };
      })
    );
  };

  const addOptionSlot = (qIdx) => {
    setDrafts((prev) =>
      prev.map((d, i) => {
        if (i !== qIdx || d.options.length >= 6) return d;
        return { ...d, options: [...d.options, ''] };
      })
    );
  };

  const removeOptionSlot = (qIdx, optIdx) => {
    setDrafts((prev) =>
      prev.map((d, i) => {
        if (i !== qIdx || d.options.length <= 2) return d;
        const nextOpts = d.options.filter((_, oIdx) => oIdx !== optIdx);
        const nextCorrect = Math.min(d.correctIdx, nextOpts.length - 1);
        return { ...d, options: nextOpts, correctIdx: Math.max(0, nextCorrect) };
      })
    );
  };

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
        style={{ maxWidth: '640px' }}
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSaving(true);
          const startAtMillis = startLocal ? new Date(startLocal).getTime() || 0 : 0;
          const endAtMillis = endLocal ? new Date(endLocal).getTime() || 0 : 0;
          await onConfirm({
            courseId,
            title,
            durationMinutes,
            startAtMillis,
            endAtMillis,
            imageFile,
            departmentId: chosenDept?.id || selectedCourseObj?.departmentId || null,
            departmentName: chosenDept?.name || selectedCourseObj?.departmentName || null,
            academicYear: academicYear.trim() || 'ALL',
            sectionName: sectionName.trim() || null,
            prompts: drafts.map((d) => d.prompt),
            optionBlocks: drafts.map((d) => d.options.map((x) => x.trim()).filter(Boolean).join('|')),
            correctIndices: drafts.map((d) => d.correctIdx)
          });
          setSaving(false);
        }}
      >
        <h3 style={{ margin: 0 }}>{strings.createQuizAction}</h3>
        <span className="field-label">{strings.selectCourseLabel}</span>
        <div className="chip-scroll">
          {courses.map((c) => (
            <button
              key={c.id}
              type="button"
              className={`m3-chip ${courseId === c.id ? 'selected' : ''}`}
              onClick={() => handleSelectCourse(c)}
            >
              {c.title}
            </button>
          ))}
        </div>

        {departments.length > 0 ? (
          <select
            className="m3-input"
            value={deptId}
            onChange={(e) => {
              setDeptId(e.target.value);
              setAcademicYear('');
            }}
          >
            <option value="">{strings.allDepartments}</option>
            {departments.map((d) => (
              <option key={d.id} value={d.id}>{d.name}</option>
            ))}
          </select>
        ) : null}

        <div className="row-gap">
          <input
            className="m3-input"
            list="quiz-year-options"
            placeholder={strings.allYears}
            value={academicYear}
            onChange={(e) => setAcademicYear(e.target.value)}
          />
          {chosenDept?.years?.length ? (
            <datalist id="quiz-year-options">
              {chosenDept.years.map((yr) => (
                <option key={yr} value={yr} />
              ))}
            </datalist>
          ) : null}
          <input
            className="m3-input"
            placeholder={strings.allSectionsOption}
            value={sectionName}
            onChange={(e) => setSectionName(e.target.value)}
          />
        </div>

        <div className="field-group">
          <label className="field-label">{strings.courseTitleLabel}</label>
          <input className="m3-input" value={title} onChange={(e) => setTitle(e.target.value)} required />
        </div>

        <span className="field-label">{strings.durationLabel}</span>
        <div className="chip-row">
          {[10, 15, 30, 60].map((mins) => (
            <button
              key={mins}
              type="button"
              className={`m3-chip ${durationMinutes === mins ? 'selected' : ''}`}
              onClick={() => setDurationMinutes(mins)}
            >
              {mins} {strings.minutesShort}
            </button>
          ))}
        </div>

        <span className="field-label">{strings.quizScheduleLabel}</span>
        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <div className="field-group" style={{ flex: '1 1 200px' }}>
            <label className="field-label">{strings.quizStartLabel}</label>
            <input
              className="m3-input"
              type="datetime-local"
              value={startLocal}
              onChange={(e) => setStartLocal(e.target.value)}
            />
          </div>
          <div className="field-group" style={{ flex: '1 1 200px' }}>
            <label className="field-label">{strings.quizEndLabel}</label>
            <input
              className="m3-input"
              type="datetime-local"
              value={endLocal}
              onChange={(e) => setEndLocal(e.target.value)}
            />
          </div>
        </div>

        <span className="field-label">{strings.quizAttachImageLabel}</span>
        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-outlined" onClick={pickImage}>
            <ImageIcon size={16} />
            <span>{strings.attachPhotoAction}</span>
          </button>
          {imageFile ? (
            <div className="row-gap pill pill-secondary" style={{ padding: '6px 10px' }}>
              <span>{imageFile.name}</span>
              <button
                type="button"
                className="icon-btn"
                style={{ width: '24px', height: '24px' }}
                onClick={() => setImageFile(null)}
              >
                <X size={13} />
              </button>
            </div>
          ) : null}
        </div>

        {drafts.map((draft, qIdx) => (
          <div key={qIdx} className="m3-subsurface">
            <div className="row-between">
              <span style={{ fontWeight: 700, color: 'var(--primary)', fontSize: '0.85rem' }}>
                {strings.questionWord} {qIdx + 1}
              </span>
              {draft.options.length < 6 ? (
                <button
                  type="button"
                  className="btn btn-text"
                  style={{ minHeight: '30px', padding: '4px 10px', fontSize: '0.8rem' }}
                  onClick={() => addOptionSlot(qIdx)}
                >
                  {strings.addOptionAction}
                </button>
              ) : null}
            </div>
            <input
              className="m3-input"
              placeholder={`${strings.questionWord} ${qIdx + 1}`}
              value={draft.prompt}
              onChange={(e) => updateDraft(qIdx, { prompt: e.target.value })}
              required
            />
            {draft.options.map((optVal, optIdx) => (
              <div key={optIdx} className="row-gap">
                <input
                  className="m3-input"
                  style={{ flex: 1 }}
                  placeholder={LETTERS[optIdx] || String(optIdx + 1)}
                  value={optVal}
                  onChange={(e) => updateOption(qIdx, optIdx, e.target.value)}
                  required={optIdx < 2}
                />
                {draft.options.length > 2 ? (
                  <button
                    type="button"
                    className="icon-btn"
                    style={{ width: '32px', height: '32px', color: 'var(--error)' }}
                    onClick={() => removeOptionSlot(qIdx, optIdx)}
                  >
                    <X size={14} />
                  </button>
                ) : null}
              </div>
            ))}
            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              {draft.options.map((_, optIdx) => (
                <label key={optIdx} className="row-gap" style={{ cursor: 'pointer', fontSize: '0.85rem' }}>
                  <input
                    type="radio"
                    name={`correct-${qIdx}`}
                    checked={draft.correctIdx === optIdx}
                    onChange={() => updateDraft(qIdx, { correctIdx: optIdx })}
                  />
                  <span>{LETTERS[optIdx] || optIdx + 1}</span>
                </label>
              ))}
            </div>
          </div>
        ))}

        {drafts.length < 15 ? (
          <button
            type="button"
            className="btn btn-outlined"
            onClick={() =>
              setDrafts((prev) => [
                ...prev,
                { prompt: '', options: ['', '', '', ''], correctIdx: 0 }
              ])
            }
          >
            {strings.addQuestionAction}
          </button>
        ) : null}

        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? <span className="spinner" /> : strings.saveQuizAction}
          </button>
        </div>
      </form>
    </div>
  );
}
